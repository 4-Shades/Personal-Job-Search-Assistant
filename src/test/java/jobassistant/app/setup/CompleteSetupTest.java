package jobassistant.app.setup;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.VaultSession;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.InMemoryAppConfigStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 2: first-run setup (SRS-57, SRS-59). */
@Tag("usecase")
@Tag("SRS-57")
@DisplayName("Complete setup")
class CompleteSetupTest {

    private static final Path FOLDER = Path.of("data");
    private static final OllamaEndpoint OTHER = OllamaEndpoint.parse("http://127.0.0.1:11500", "qwen2.5:3b");

    private final FakeVaults vaults = new FakeVaults();
    private final InMemoryAppConfigStore config = new InMemoryAppConfigStore();
    private final CompleteSetup setup = new CompleteSetup(vaults, config);

    private static SetupRequest request(Path folder, String passphrase, String confirmation, boolean understood) {
        return new SetupRequest(folder, passphrase.toCharArray(), confirmation.toCharArray(), understood, OTHER);
    }

    @Test
    @DisplayName("creates the vault in the chosen folder, saves the Ollama settings in it and remembers the folder")
    void completes() {
        SetupResult result = setup.complete(request(FOLDER, "correct horse", "correct horse", true));

        assertThat(result).isInstanceOf(SetupResult.Completed.class);
        VaultSession session = ((SetupResult.Completed) result).session();
        assertThat(session.transactions().inTransaction(session.settings()::ollamaEndpoint)).isEqualTo(OTHER);
        assertThat(vaults.exists(FOLDER)).isTrue();
        assertThat(config.dataFolder()).hasValue(FOLDER);
    }

    @Test
    @Tag("SRS-59")
    @DisplayName("is refused until the user confirms that a lost passphrase cannot be recovered")
    void needsUnderstanding() {
        SetupResult result = setup.complete(request(FOLDER, "correct horse", "correct horse", false));

        assertThat(result).isEqualTo(new SetupResult.Refused(
                "Confirm that you understand a lost passphrase cannot be recovered"));
        assertThat(vaults.exists(FOLDER)).isFalse();
    }

    @Test
    @DisplayName("is refused for a short or mistyped passphrase, and nothing is created")
    void refusesWeakPassphrase() {
        assertThat(setup.complete(request(FOLDER, "short", "short", true)))
                .isEqualTo(new SetupResult.Refused("The passphrase must have at least 12 characters"));
        assertThat(setup.complete(request(FOLDER, "correct horse", "correct house", true)))
                .isEqualTo(new SetupResult.Refused("The two passphrases are not the same"));
        assertThat(vaults.exists(FOLDER)).isFalse();
        assertThat(config.dataFolder()).isEmpty();
    }

    @Test
    @DisplayName("is refused without a data folder, or in a folder that already holds a vault")
    void refusesFolder() {
        assertThat(setup.complete(request(null, "correct horse", "correct horse", true)))
                .isEqualTo(new SetupResult.Refused("Choose a data folder"));

        vaults.existing(FOLDER, "another passphrase");
        assertThat(setup.complete(request(FOLDER, "correct horse", "correct horse", true)))
                .isEqualTo(new SetupResult.Refused("This folder already holds a vault"));
    }

    @Test
    @DisplayName("an existing vault can be used instead: the folder is remembered for unlocking")
    void adoptsExistingVault() {
        vaults.existing(FOLDER, "correct horse");

        assertThat(setup.useExisting(FOLDER)).isTrue();
        assertThat(config.dataFolder()).hasValue(FOLDER);
        assertThat(setup.useExisting(Path.of("empty"))).isFalse();
    }
}
