package jobassistant.infra.document;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import jobassistant.app.port.DocumentExporter;
import jobassistant.domain.document.DocumentOutline.Line;
import jobassistant.domain.document.DocumentOutline.LineKind;
import org.apache.poi.xwpf.usermodel.Borders;
import org.apache.poi.xwpf.usermodel.LineSpacingRule;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFAbstractNum;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTAbstractNum;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTInd;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTLvl;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STNumberFormat;

/**
 * Writes DOCX files with POI: one column of plain paragraphs, which people and applicant tracking
 * systems both read. Skills share one paragraph, and so do the sentences of a letter.
 */
public final class DocxExporter implements DocumentExporter {

    private static final String FONT = "Calibri";
    private static final int TEXT_SIZE = 11;
    /** One inch, in twentieths of a point. */
    private static final int MARGIN = 1_440;

    @Override
    public byte[] export(List<Line> lines) {
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // POI would name itself as the author.
            document.getProperties().getCoreProperties().setCreator("");
            margins(document);
            BigInteger bullets = null;
            for (int i = 0; i < lines.size(); i++) {
                Line line = lines.get(i);
                List<String> group = new ArrayList<>(List.of(line.text()));
                while (isJoined(line.kind()) && i + 1 < lines.size() && lines.get(i + 1).kind() == line.kind()) {
                    group.add(lines.get(++i).text());
                }
                XWPFParagraph paragraph = document.createParagraph();
                if (line.kind() == LineKind.CLAIM) {
                    if (bullets == null) {
                        bullets = bulletList(document);
                    }
                    paragraph.setNumID(bullets);
                }
                String text = group.stream().map(DocxExporter::printable)
                        .collect(Collectors.joining(line.kind() == LineKind.SKILL ? ", " : " "));
                format(paragraph, line.kind()).setText(text);
            }
            document.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean isJoined(LineKind kind) {
        return kind == LineKind.SKILL || kind == LineKind.SENTENCE;
    }

    private static XWPFRun format(XWPFParagraph paragraph, LineKind kind) {
        paragraph.setSpacingBetween(1.08, LineSpacingRule.AUTO);
        paragraph.setSpacingAfter(0);
        XWPFRun run = paragraph.createRun();
        run.setFontFamily(FONT);
        run.setFontSize(TEXT_SIZE);
        switch (kind) {
            case NAME -> {
                run.setBold(true);
                run.setFontSize(18);
                paragraph.setAlignment(ParagraphAlignment.CENTER);
            }
            case CONTACT -> {
                paragraph.setAlignment(ParagraphAlignment.CENTER);
                paragraph.setSpacingAfter(120);
            }
            case HEADING -> {
                run.setBold(true);
                run.setFontSize(13);
                paragraph.setSpacingBefore(200);
                paragraph.setSpacingAfter(60);
                paragraph.setBorderBottom(Borders.SINGLE);
                paragraph.setKeepNext(true);
            }
            case ENTRY -> {
                run.setBold(true);
                paragraph.setSpacingBefore(80);
                paragraph.setKeepNext(true);
            }
            case TEXT, SENTENCE -> paragraph.setSpacingAfter(160);
            case FIELD, CLAIM, SKILL -> { }
        }
        return run;
    }

    private static BigInteger bulletList(XWPFDocument document) {
        CTAbstractNum list = CTAbstractNum.Factory.newInstance();
        list.setAbstractNumId(BigInteger.ZERO);
        CTLvl level = list.addNewLvl();
        level.setIlvl(BigInteger.ZERO);
        level.addNewStart().setVal(BigInteger.ONE);
        level.addNewNumFmt().setVal(STNumberFormat.BULLET);
        level.addNewLvlText().setVal("\u2022");
        CTInd indent = level.addNewPPr().addNewInd();
        indent.setLeft(BigInteger.valueOf(360));
        indent.setHanging(BigInteger.valueOf(240));
        return document.createNumbering().addNum(
                document.getNumbering().addAbstractNum(new XWPFAbstractNum(list)));
    }

    private static void margins(XWPFDocument document) {
        CTPageMar margins = document.getDocument().getBody().addNewSectPr().addNewPgMar();
        BigInteger inch = BigInteger.valueOf(MARGIN);
        margins.setTop(inch);
        margins.setBottom(inch);
        margins.setLeft(inch);
        margins.setRight(inch);
    }

    /** Control characters, which evidence from a PDF can hold, would make the file unreadable for Word. */
    private static String printable(String text) {
        return text.replaceAll("[\\p{Cc}\\uFFFE\\uFFFF]+", " ");
    }
}
