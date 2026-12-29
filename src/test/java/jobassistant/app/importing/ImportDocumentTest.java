package jobassistant.app.importing;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.YearMonth;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.ProfileSuggestion;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryDocumentStore;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import jobassistant.testfixtures.InMemoryProfileRepository;
import jobassistant.testfixtures.ProfileBuilder;
import jobassistant.testfixtures.StubDocumentReader;
import jobassistant.app.port.DocumentReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 4: importing a document produces Inferred evidence and profile suggestions. */
@Tag("usecase")
@Tag("SRS-7")
@Tag("SRS-10")
@DisplayName("Import document")
class ImportDocumentTest {

    private static final String RESUME = """
            EXPERIENCE
            Junior Developer, Acme Corp | Jun 2025 - Mar 2026
            • Built a REST API for inventory tracking
            SKILLS
            Java, Spring Boot
            """;
    private static final Employment ACME = Employment.between(
            "Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3));
    private static final Path FILE = Path.of("resume.pdf");

    private final InMemoryEvidenceRepository evidence = new InMemoryEvidenceRepository();
    private final InMemoryProfileRepository profile = new InMemoryProfileRepository();
    private final InMemoryDocumentStore documents = new InMemoryDocumentStore();

    private ImportDocument importer(DocumentReader reader) {
        return new ImportDocument(new ImmediateTransactions(), reader, documents, evidence, profile);
    }

    private ImportResult.Imported imported(ImportResult result) {
        assertThat(result).isInstanceOf(ImportResult.Imported.class);
        return (ImportResult.Imported) result;
    }

    @Test
    @DisplayName("Scenario: every new item is Inferred and records the file as its source")
    void itemsAreInferredWithSource() {
        ImportResult.Imported result = imported(importer(StubDocumentReader.withText(RESUME)).importFile(FILE));

        assertThat(result.added()).hasSize(3)
                .allSatisfy(item -> {
                    assertThat(item.status()).isEqualTo(EvidenceStatus.INFERRED);
                    assertThat(item.source()).isEqualTo(EvidenceSource.document("resume.pdf"));
                });
        assertThat(evidence.findAll()).containsExactlyElementsOf(result.added());
    }

    @Test
    @Tag("SRS-79")
    @DisplayName("the imported file is kept in the vault")
    void fileIsStored() {
        importer(StubDocumentReader.withText(RESUME)).importFile(FILE);

        assertThat(documents.fileNames()).containsExactly("resume.pdf");
    }

    @Test
    @Tag("SRS-12")
    @DisplayName("Scenario: an imported employer is offered as a suggestion, not added to the profile")
    void employerIsSuggested() {
        ImportResult.Imported result = imported(importer(StubDocumentReader.withText(RESUME)).importFile(FILE));

        assertThat(result.suggestions()).containsExactly(
                new ProfileSuggestion(ACME, EvidenceSource.document("resume.pdf")));
        assertThat(profile.load().fields()).isEmpty();
    }

    @Test
    @DisplayName("a field already in the profile is not suggested again")
    void knownFieldNotSuggested() {
        profile.save(ProfileBuilder.aProfile().employment(ACME).build());

        assertThat(imported(importer(StubDocumentReader.withText(RESUME)).importFile(FILE)).suggestions()).isEmpty();
    }

    @Test
    @DisplayName("importing the same file again adds nothing twice")
    void reimport() {
        importer(StubDocumentReader.withText(RESUME)).importFile(FILE);

        ImportResult.Imported again = imported(importer(StubDocumentReader.withText(RESUME)).importFile(FILE));

        assertThat(again.added()).isEmpty();
        assertThat(again.alreadyPresent()).isEqualTo(3);
        assertThat(evidence.findAll()).hasSize(3);
        assertThat(documents.fileNames()).hasSize(1);
    }

    @Test
    @DisplayName("an item the user already has, of the same type, is skipped whatever its case or source")
    void existingItemSkipped() {
        EvidenceItem typed = anEvidence().skill("java").verified().build();
        evidence.save(typed);

        ImportResult.Imported result = imported(importer(StubDocumentReader.withText(RESUME)).importFile(FILE));

        assertThat(result.added()).extracting(EvidenceItem::text)
                .containsExactly("Built a REST API for inventory tracking", "Spring Boot");
        assertThat(result.alreadyPresent()).isEqualTo(1);
    }

    @Test
    @DisplayName("Scenario: a file that cannot be read is rejected and nothing is created")
    void rejected() {
        ImportResult result = importer(StubDocumentReader.refusing("Only PDF and DOCX files can be imported"))
                .importFile(Path.of("notes.txt"));

        assertThat(result).isEqualTo(new ImportResult.Rejected("Only PDF and DOCX files can be imported"));
        assertThat(evidence.findAll()).isEmpty();
        assertThat(documents.fileNames()).isEmpty();
    }

    @Test
    @DisplayName("a document without known sections is refused, and neither stored nor split")
    void noSections() {
        ImportResult result = importer(StubDocumentReader.withText("Dear hiring manager,\nI apply.\n"))
                .importFile(Path.of("letter.pdf"));

        assertThat(result).isEqualTo(new ImportResult.Rejected("No sections such as Experience, Education,"
                + " Projects, Skills or Certifications were found in letter.pdf, so nothing was imported."
                + " Add the items by hand instead."));
        assertThat(documents.fileNames()).isEmpty();
    }
}
