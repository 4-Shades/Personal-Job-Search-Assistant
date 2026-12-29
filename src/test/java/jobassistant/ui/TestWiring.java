package jobassistant.ui;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Optional;
import jobassistant.infra.document.DocumentFileReader;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;

/**
 * Real vaults, config and document reader in temporary folders, a stub for Ollama, no file picked,
 * a GitHub that answers 404 to everything, and work run on the calling thread.
 */
final class TestWiring {

    private TestWiring() {
    }

    static Wiring in(Path root, StubOllamaHealth health) {
        return new Wiring(
                new PropertiesAppConfigStore(root.resolve("config")),
                new H2Vaults(VaultFixture.settings()),
                health,
                Runnable::run,
                Runnable::run,
                root.resolve("data"),
                new DocumentFileReader(),
                owner -> Optional.empty(),
                new GitHubApiClient(new RecordingHttpGateway(), Clock.systemUTC()),
                Clock.systemDefaultZone());
    }
}
