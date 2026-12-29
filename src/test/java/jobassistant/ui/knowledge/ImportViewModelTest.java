package jobassistant.ui.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import jobassistant.app.importing.ImportDocument;
import jobassistant.app.importing.ImportResult;
import jobassistant.app.port.DocumentReader;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryDocumentStore;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import jobassistant.testfixtures.InMemoryProfileRepository;
import jobassistant.testfixtures.StubDocumentReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The import action in the knowledge base view (SRS-7). */
@Tag("unit")
@Tag("SRS-7")
@DisplayName("Import view model")
class ImportViewModelTest {

    private static final String RESUME = """
            EXPERIENCE
            Junior Developer, Acme Corp | Jun 2025 - Mar 2026
            • Built a REST API
            SKILLS
            Java
            """;

    private final InMemoryEvidenceRepository evidence = new InMemoryEvidenceRepository();
    private final AtomicReference<ImportResult.Imported> imported = new AtomicReference<>();

    private ImportViewModel model(DocumentReader reader) {
        ImportDocument importer = new ImportDocument(new ImmediateTransactions(), reader, new InMemoryDocumentStore(),
                evidence, new InMemoryProfileRepository());
        return new ImportViewModel(importer, Runnable::run, Runnable::run, imported::set);
    }

    @Test
    @DisplayName("says how many Inferred items were added and that suggestions wait in the Profile tab")
    void reportsResult() {
        ImportViewModel model = model(StubDocumentReader.withText(RESUME));

        model.importFile(Path.of("resume.pdf"));

        assertThat(model.message().get()).isEqualTo("Imported resume.pdf: 2 items added as Inferred."
                + " Review them and confirm the ones that are true."
                + " 1 profile suggestion is waiting in the Profile tab.");
        assertThat(imported.get().added()).hasSize(2);
        assertThat(model.importing().get()).isFalse();
    }

    @Test
    @DisplayName("a second import of the same file says nothing new was found")
    void nothingNew() {
        ImportViewModel model = model(StubDocumentReader.withText(RESUME));
        model.importFile(Path.of("resume.pdf"));

        model.importFile(Path.of("resume.pdf"));

        assertThat(model.message().get())
                .isEqualTo("Nothing new in resume.pdf: its 2 items are already in the knowledge base.");
    }

    @Test
    @DisplayName("a rejected file shows the reason and reports no import")
    void rejected() {
        ImportViewModel model = model(StubDocumentReader.refusing("Only PDF and DOCX files can be imported"));

        model.importFile(Path.of("notes.txt"));

        assertThat(model.message().get()).isEqualTo("Only PDF and DOCX files can be imported");
        assertThat(imported.get()).isNull();
    }

    @Test
    @DisplayName("an unexpected failure is shown, not thrown")
    void failure() {
        ImportViewModel model = model(file -> {
            throw new IllegalStateException("disk unplugged");
        });

        model.importFile(Path.of("resume.pdf"));

        assertThat(model.message().get()).isEqualTo("The import failed: disk unplugged");
        assertThat(model.importing().get()).isFalse();
    }
}
