package jobassistant.infra.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import java.time.YearMonth;
import jobassistant.app.importing.ImportDocument;
import jobassistant.app.importing.ImportResult;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.ProfileSuggestion;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.ImportFixtures;
import jobassistant.testfixtures.InMemoryDocumentStore;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import jobassistant.testfixtures.InMemoryProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A synthetic resume PDF read with PDFBox becomes Inferred evidence (SRS-7, SRS-10). */
@Tag("integration")
@Tag("SRS-7")
@Tag("SRS-10")
@DisplayName("PDF resume import")
class PdfResumeImporterIT {

    @TempDir
    Path folder;

    private final InMemoryEvidenceRepository evidence = new InMemoryEvidenceRepository();

    private ImportResult importFile(Path file) {
        return new ImportDocument(new ImmediateTransactions(), new DocumentFileReader(), new InMemoryDocumentStore(),
                evidence, new InMemoryProfileRepository()).importFile(file);
    }

    @Test
    @DisplayName("produces Inferred items with the file as source, one per bullet, skill and section line")
    void producesInferredItemsWithSource() {
        ImportResult.Imported result = (ImportResult.Imported) importFile(ImportFixtures.resumePdf(folder));

        assertThat(result.added()).extracting(EvidenceItem::type, EvidenceItem::text).containsExactly(
                tuple(EvidenceType.EXPERIENCE, "Built a REST API for inventory tracking with Spring Boot"),
                tuple(EvidenceType.EXPERIENCE, "Wrote integration tests with JUnit 5"),
                tuple(EvidenceType.EDUCATION, "BS Computer Science, State University | Aug 2021 - May 2025"),
                tuple(EvidenceType.PROJECT, "Built the " + ImportFixtures.PHRASE + " budgeting tool in JavaFX"),
                tuple(EvidenceType.PROJECT, "Library booking app with an H2 database"),
                tuple(EvidenceType.SKILL, "Java"),
                tuple(EvidenceType.SKILL, "Spring Boot"),
                tuple(EvidenceType.SKILL, "SQL"),
                tuple(EvidenceType.SKILL, "Git"),
                tuple(EvidenceType.CERTIFICATION, "Oracle Certified Associate Java SE 8, Oracle, Jan 2026"));
        assertThat(result.added()).allSatisfy(item -> {
            assertThat(item.status()).isEqualTo(EvidenceStatus.INFERRED);
            assertThat(item.source()).isEqualTo(EvidenceSource.document("resume.pdf"));
        });
    }

    @Test
    @Tag("SRS-12")
    @DisplayName("suggests the employment, education and certification it lists")
    void suggestsStructuredFields() {
        ImportResult.Imported result = (ImportResult.Imported) importFile(ImportFixtures.resumePdf(folder));

        assertThat(result.suggestions()).extracting(ProfileSuggestion::field).containsExactly(
                Employment.between("Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3)),
                Education.between("State University", "BS Computer Science", YearMonth.of(2021, 8),
                        YearMonth.of(2025, 5)),
                Certification.of("Oracle Certified Associate Java SE 8", "Oracle", YearMonth.of(2026, 1)));
    }

    @Test
    @DisplayName("contact details at the top are not imported")
    void noContactDetails() {
        ImportResult.Imported result = (ImportResult.Imported) importFile(ImportFixtures.resumePdf(folder));

        assertThat(result.added()).extracting(EvidenceItem::text)
                .noneMatch(text -> text.contains("Jordan") || text.contains("@") || text.contains("912"));
    }

    @Test
    @DisplayName("a damaged PDF is rejected cleanly and nothing is created")
    void damaged() {
        ImportResult result = importFile(ImportFixtures.damagedPdf(folder));

        assertThat(result).isEqualTo(new ImportResult.Rejected(
                "damaged.pdf could not be read. It may be damaged or protected with a password."));
        assertThat(evidence.findAll()).isEmpty();
    }

    @Test
    @DisplayName("Scenario: an unsupported file is rejected cleanly")
    void unsupported() {
        ImportResult result = importFile(ImportFixtures.textFile(folder));

        assertThat(result).isEqualTo(new ImportResult.Rejected("Only PDF and DOCX files can be imported"));
        assertThat(evidence.findAll()).isEmpty();
    }

    @Test
    @DisplayName("a missing file is rejected cleanly")
    void missing() {
        assertThat(importFile(folder.resolve("gone.pdf")))
                .isEqualTo(new ImportResult.Rejected("gone.pdf could not be found"));
    }
}
