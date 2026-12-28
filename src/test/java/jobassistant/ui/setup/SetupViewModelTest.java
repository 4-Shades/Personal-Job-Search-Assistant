package jobassistant.ui.setup;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.OllamaStatus;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.app.setup.CompleteSetup;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.InMemoryAppConfigStore;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.ui.setup.SetupViewModel.Step;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md sections 2 and 3: the setup wizard's logic, without JavaFX controls. */
@Tag("unit")
@Tag("SRS-57")
@DisplayName("Setup view model")
class SetupViewModelTest {

    private static final Path SUGGESTED = Path.of("suggested");

    private final FakeVaults vaults = new FakeVaults();
    private final InMemoryAppConfigStore config = new InMemoryAppConfigStore();
    private final StubOllamaHealth health = StubOllamaHealth.unreachable();
    private SetupViewModel model;

    @BeforeEach
    void create() {
        model = new SetupViewModel(new CompleteSetup(vaults, config), new CheckOllama(health),
                Runnable::run, Runnable::run, SUGGESTED, null);
    }

    private void toPassphraseStep() {
        model.next();
        model.next();
    }

    @Nested
    @Tag("SRS-3")
    @Tag("V14")
    @DisplayName("Ollama step")
    class OllamaStep {

        @Test
        @DisplayName("starts with a check of Ollama and the model, and shows the setup steps when it fails")
        void checksOllamaFirst() {
            model.start();

            assertThat(model.step().get()).isEqualTo(Step.OLLAMA);
            assertThat(model.ollama().summary().get()).startsWith("Ollama cannot be reached");
            assertThat(model.ollama().steps()).isNotEmpty();
            assertThat(model.ollama().ready().get()).isFalse();
        }

        @Test
        @DisplayName("Scenario: setup can be completed with Ollama missing")
        void canFinishWithoutOllama() {
            model.start();
            toPassphraseStep();
            model.understood().set(true);
            AtomicReference<VaultSession> done = new AtomicReference<>();

            model.finish("correct horse".toCharArray(), "correct horse".toCharArray(), done::set);

            assertThat(done.get()).isNotNull();
            assertThat(vaults.exists(SUGGESTED)).isTrue();
        }

        @Test
        @DisplayName("checking again after Ollama starts shows it as ready")
        void checkAgain() {
            model.start();
            health.answer(new OllamaStatus.Ready());

            model.ollama().check();

            assertThat(model.ollama().ready().get()).isTrue();
            assertThat(model.ollama().steps()).isEmpty();
        }

        @Test
        @Tag("SRS-2")
        @DisplayName("the address and model can be changed, and setup stores them in the vault")
        void editedEndpointIsUsedAndStored() {
            model.ollama().address().set("http://127.0.0.1:11500");
            model.ollama().model().set("qwen2.5:3b");
            model.ollama().check();
            toPassphraseStep();
            model.understood().set(true);
            AtomicReference<VaultSession> done = new AtomicReference<>();

            model.finish("correct horse".toCharArray(), "correct horse".toCharArray(), done::set);

            OllamaEndpoint expected = OllamaEndpoint.parse("http://127.0.0.1:11500", "qwen2.5:3b");
            assertThat(health.checked()).containsExactly(expected);
            VaultSession session = done.get();
            assertThat(session.transactions().inTransaction(session.settings()::ollamaEndpoint)).isEqualTo(expected);
        }

        @Test
        @DisplayName("an unusable address is explained and keeps the wizard on this step")
        void badAddressBlocks() {
            model.ollama().address().set("localhost:11434");

            model.next();

            assertThat(model.step().get()).isEqualTo(Step.OLLAMA);
            assertThat(model.error().get()).isEqualTo("The Ollama address must start with http:// or https://");
        }
    }

    @Nested
    @DisplayName("Data folder step")
    class DataFolderStep {

        @Test
        @DisplayName("suggests a data folder the user can change")
        void suggestsFolder() {
            assertThat(model.dataFolder().get()).isEqualTo(SUGGESTED.toString());
        }

        @Test
        @DisplayName("needs a folder before going on")
        void needsFolder() {
            model.next();
            model.dataFolder().set(" ");

            model.next();

            assertThat(model.step().get()).isEqualTo(Step.DATA_FOLDER);
            assertThat(model.error().get()).isEqualTo("Choose a data folder");
        }

        @Test
        @DisplayName("a folder that already holds a vault can be used and unlocked instead")
        void existingVault() {
            vaults.existing(SUGGESTED, "correct horse");
            model.next();

            model.next();

            assertThat(model.step().get()).isEqualTo(Step.DATA_FOLDER);
            assertThat(model.existingVaultFound().get()).isTrue();
            AtomicReference<Path> unlockFolder = new AtomicReference<>();
            model.useExistingVault(unlockFolder::set);
            assertThat(unlockFolder.get()).isEqualTo(SUGGESTED);
            assertThat(config.dataFolder()).hasValue(SUGGESTED);
        }

        @Test
        @DisplayName("back returns to the previous step")
        void back() {
            model.next();
            model.back();

            assertThat(model.step().get()).isEqualTo(Step.OLLAMA);
        }
    }

    @Nested
    @Tag("SRS-59")
    @DisplayName("Passphrase step")
    class PassphraseStep {

        @Test
        @DisplayName("Scenario: creating the passphrase warns that it cannot be recovered, and names the export")
        void warns() {
            toPassphraseStep();

            assertThat(model.step().get()).isEqualTo(Step.PASSPHRASE);
            assertThat(SetupViewModel.NO_RECOVERY_WARNING).contains("cannot be recovered");
            assertThat(SetupViewModel.EXPORT_NOTE).contains("export");
        }

        @Test
        @DisplayName("finishing is refused until the warning is acknowledged")
        void needsAcknowledgement() {
            toPassphraseStep();
            AtomicBoolean done = new AtomicBoolean();

            model.finish("correct horse".toCharArray(), "correct horse".toCharArray(), session -> done.set(true));

            assertThat(done).isFalse();
            assertThat(model.error().get()).isEqualTo("Confirm that you understand a lost passphrase cannot be recovered");
        }

        @Test
        @DisplayName("a short passphrase is refused with the reason")
        void shortPassphrase() {
            toPassphraseStep();
            model.understood().set(true);

            model.finish("short".toCharArray(), "short".toCharArray(), session -> { });

            assertThat(model.error().get()).isEqualTo("The passphrase must have at least 12 characters");
            assertThat(model.busy().get()).isFalse();
        }
    }

    @Test
    @DisplayName("a notice from start, such as a missing vault, is shown first")
    void showsNotice() {
        SetupViewModel withNotice = new SetupViewModel(new CompleteSetup(vaults, config), new CheckOllama(health),
                Runnable::run, Runnable::run, SUGGESTED, "No vault was found in old.");

        assertThat(withNotice.error().get()).isEqualTo("No vault was found in old.");
    }
}
