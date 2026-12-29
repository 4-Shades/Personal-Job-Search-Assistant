package jobassistant.infra.document;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import jobassistant.app.port.DocumentContent;
import jobassistant.app.port.DocumentReader;
import jobassistant.app.port.DocumentRejectedException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

/**
 * Reads PDF files with PDFBox and DOCX files with POI (SRS-7). The file is read into memory and
 * parsed from there, so no copy of its text is written to a temporary file. Control and format
 * characters are removed from the text before anything shows it (SRS-88).
 *
 * <p>DOCX paragraphs are separated by blank lines; PDF text keeps its visual lines.
 */
public final class DocumentFileReader implements DocumentReader {

    public static final long MAX_BYTES = 20L * 1024 * 1024;
    public static final String PDF = "application/pdf";
    public static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    @Override
    public DocumentContent read(Path file) {
        Objects.requireNonNull(file, "file");
        String name = file.getFileName().toString();
        String lower = name.toLowerCase(Locale.ROOT);
        boolean pdf = lower.endsWith(".pdf");
        if (!pdf && !lower.endsWith(".docx")) {
            throw new DocumentRejectedException("Only PDF and DOCX files can be imported");
        }
        if (!Files.isRegularFile(file)) {
            throw new DocumentRejectedException(name + " could not be found");
        }
        byte[] bytes;
        try {
            if (Files.size(file) > MAX_BYTES) {
                throw new DocumentRejectedException(name + " is larger than 20 MB and cannot be imported");
            }
            bytes = Files.readAllBytes(file);
        } catch (IOException e) {
            throw new DocumentRejectedException(name + " could not be read", e);
        }
        String text;
        try {
            text = clean(pdf ? pdfText(bytes) : docxText(bytes));
        } catch (IOException | RuntimeException e) {
            throw new DocumentRejectedException(
                    name + " could not be read. It may be damaged or protected with a password.", e);
        }
        if (text.isBlank()) {
            throw new DocumentRejectedException(
                    name + " has no text to import. Scanned images of text cannot be read.");
        }
        return new DocumentContent(name, pdf ? PDF : DOCX, bytes, text);
    }

    private static String pdfText(byte[] bytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            stripper.setLineSeparator("\n");
            return stripper.getText(document);
        }
    }

    private static String docxText(byte[] bytes) throws IOException {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            List<String> paragraphs = new ArrayList<>();
            for (IBodyElement element : document.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    paragraphs.add(paragraph.getText());
                } else if (element instanceof XWPFTable table) {
                    for (XWPFTableRow row : table.getRows()) {
                        for (XWPFTableCell cell : row.getTableCells()) {
                            paragraphs.add(cell.getText());
                        }
                    }
                }
            }
            return String.join("\n\n", paragraphs);
        }
    }

    /** Unix line ends; no control or format characters except new line and tab; plain spaces. */
    static String clean(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n')
                .replace('\u00A0', ' ')
                .replaceAll("[\\p{Cc}\\p{Cf}&&[^\\n\\t]]", "");
    }
}
