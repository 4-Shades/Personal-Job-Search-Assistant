package jobassistant.infra.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import java.util.List;
import jobassistant.app.importing.ImportDocument;
import jobassistant.app.importing.ImportResult;
import jobassistant.app.port.DocumentContent;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.ImportFixtures;
import jobassistant.testfixtures.InMemoryDocumentStore;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import jobassistant.testfixtures.InMemoryProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A synthetic OJT report DOCX read with POI becomes Inferred evidence (SRS-7, SRS-10). */
@Tag("integration")
@Tag("SRS-7")
@Tag("SRS-10")
@DisplayName("DOCX OJT report import")
class DocxReportImporterIT {

    @TempDir
    Path folder;

    private final InMemoryEvidenceRepository evidence = new InMemoryEvidenceRepository();

    private ImportResult importFile(Path file) {
        return new ImportDocument(new ImmediateTransactions(), new DocumentFileReader(), new InMemoryDocumentStore(),
                evidence, new InMemoryProfileRepository()).importFile(file);
    }

    @Test
    @DisplayName("produces Inferred experience and skill items with the file as source")
    void producesInferredItemsWithSource() {
        ImportResult.Imported result = (ImportResult.Imported) importFile(ImportFixtures.ojtReportDocx(folder));

        assertThat(result.added()).extracting(EvidenceItem::type, EvidenceItem::text).containsExactly(
                tuple(EvidenceType.EXPERIENCE, "Maintained the help desk ticket tracker written in PHP"),
                tuple(EvidenceType.EXPERIENCE, "Migrated 40 user accounts to Active Directory"),
                tuple(EvidenceType.EXPERIENCE, "Automated the weekly backup report with a Python script"),
                tuple(EvidenceType.SKILL, "Python"),
                tuple(EvidenceType.SKILL, "Active Directory"),
                tuple(EvidenceType.SKILL, "PHP"));
        assertThat(result.added()).allSatisfy(item -> {
            assertThat(item.status()).isEqualTo(EvidenceStatus.INFERRED);
            assertThat(item.source()).isEqualTo(EvidenceSource.document("ojt-report.docx"));
        });
    }

    @Test
    @DisplayName("an empty DOCX is rejected with the reason")
    void empty() {
        assertThat(importFile(ImportFixtures.emptyDocx(folder))).isEqualTo(new ImportResult.Rejected(
                "empty.docx has no text to import. Scanned images of text cannot be read."));
    }

    @Test
    @DisplayName("text in tables is read too, and control characters are removed")
    void tablesAndControlCharacters() throws Exception {
        Path file = folder.resolve("table.docx");
        try (var document = new org.apache.poi.xwpf.usermodel.XWPFDocument();
                var out = java.nio.file.Files.newOutputStream(file)) {
            document.createParagraph().createRun().setText("SKILLS");
            var table = document.createTable(1, 2);
            table.getRow(0).getCell(0).setText("Java\u0007");
            table.getRow(0).getCell(1).setText("Kotlin");
            document.write(out);
        }

        DocumentContent content = new DocumentFileReader().read(file);

        assertThat(content.text()).contains("Java").contains("Kotlin").doesNotContain("\u0007");
        assertThat(content.mediaType())
                .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        assertThat(List.of(content.fileName())).containsExactly("table.docx");
    }
}
