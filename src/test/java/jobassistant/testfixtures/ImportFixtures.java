package jobassistant.testfixtures;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

/**
 * Synthetic import files, written when a test runs (TDD.md section 11). Every name, address and
 * employer is made up (SRS-87). {@link #PHRASE} is in the resume so scans can look for it.
 */
public final class ImportFixtures {

    /** A phrase that appears only in the synthetic resume. */
    public static final String PHRASE = "Quokka Ledger 7731";

    public static final List<String> RESUME = List.of(
            "Jordan Reyes",
            "jordan.reyes@example.com | +63 912 345 6789",
            "SUMMARY",
            "Junior developer who likes clean code.",
            "EXPERIENCE",
            "Junior Developer, Acme Corp | Jun 2025 - Mar 2026",
            "\u2022 Built a REST API for inventory tracking with Spring Boot",
            "\u2022 Wrote integration tests with JUnit 5",
            "EDUCATION",
            "BS Computer Science, State University | Aug 2021 - May 2025",
            "PROJECTS",
            "\u2022 Built the " + PHRASE + " budgeting tool in JavaFX",
            "\u2022 Library booking app with an H2 database",
            "SKILLS",
            "Java, Spring Boot, SQL, Git",
            "CERTIFICATIONS",
            "Oracle Certified Associate Java SE 8, Oracle, Jan 2026");

    public static final List<String> OJT_REPORT = List.of(
            "On-the-Job Training Report",
            "Trainee: Jordan Reyes",
            "Host company: Beta Inc",
            "DUTIES AND RESPONSIBILITIES",
            "1. Maintained the help desk ticket tracker written in PHP",
            "2. Migrated 40 user accounts to Active Directory",
            "ACCOMPLISHMENTS",
            "- Automated the weekly backup report with a Python script",
            "SKILLS LEARNED",
            "Python, Active Directory, PHP");

    private ImportFixtures() {
    }

    public static Path resumePdf(Path folder) {
        return pdf(folder.resolve("resume.pdf"), RESUME);
    }

    public static Path ojtReportDocx(Path folder) {
        return docx(folder.resolve("ojt-report.docx"), OJT_REPORT);
    }

    /** A file named .pdf that is not a PDF. */
    public static Path damagedPdf(Path folder) {
        return write(folder.resolve("damaged.pdf"), "%PDF-1.7 this is not really a PDF".getBytes(StandardCharsets.US_ASCII));
    }

    /** A valid DOCX with no text. */
    public static Path emptyDocx(Path folder) {
        return docx(folder.resolve("empty.docx"), List.of());
    }

    public static Path textFile(Path folder) {
        return write(folder.resolve("notes.txt"), "SKILLS\nJava\n".getBytes(StandardCharsets.UTF_8));
    }

    public static Path pdf(Path file, List<String> lines) {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                content.setLeading(14);
                content.newLineAtOffset(56, 740);
                for (String line : lines) {
                    content.showText(line);
                    content.newLine();
                }
                content.endText();
            }
            document.save(file.toFile());
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Path docx(Path file, List<String> lines) {
        try (XWPFDocument document = new XWPFDocument(); OutputStream out = Files.newOutputStream(file)) {
            for (String line : lines) {
                document.createParagraph().createRun().setText(line);
            }
            document.write(out);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path write(Path file, byte[] bytes) {
        try {
            return Files.write(file, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
