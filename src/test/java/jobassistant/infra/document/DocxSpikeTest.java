package jobassistant.infra.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Phase 3 DOCX spike (TDD.md slice 0.2): POI writes a document that it can read
 * back, including non-ASCII text. The real exporter comes in phase 19 (SRS-42).
 */
@Tag("integration")
@DisplayName("DOCX spike")
class DocxSpikeTest {

    @TempDir
    Path folder;

    @Test
    @DisplayName("a heading, a paragraph and a bullet written with POI read back unchanged")
    void roundTrip() throws IOException {
        Path file = folder.resolve("resume.docx");
        List<String> written = List.of(
                "Juan dela Cruz",
                "Built a REST API for inventory tracking with Spring Boot.",
                "Peñafrancia Tech Fair 2026 – 1st place");

        try (var document = new XWPFDocument(); OutputStream out = Files.newOutputStream(file)) {
            XWPFParagraph heading = document.createParagraph();
            XWPFRun name = heading.createRun();
            name.setBold(true);
            name.setFontSize(16);
            name.setText(written.get(0));
            document.createParagraph().createRun().setText(written.get(1));
            document.createParagraph().createRun().setText(written.get(2));
            document.write(out);
        }

        List<String> read;
        boolean firstRunBold;
        try (InputStream in = Files.newInputStream(file); var document = new XWPFDocument(in)) {
            read = document.getParagraphs().stream().map(XWPFParagraph::getText).toList();
            firstRunBold = document.getParagraphs().getFirst().getRuns().getFirst().isBold();
        }

        assertThat(read).containsExactlyElementsOf(written);
        assertThat(firstRunBold).isTrue();
        assertThat(Files.size(file)).isPositive();
    }
}
