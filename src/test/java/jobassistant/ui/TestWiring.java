package jobassistant.ui;

import java.nio.file.Path;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;

/** Real vaults and config in temporary folders, a stub for Ollama, and work run on the calling thread. */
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
                root.resolve("data"));
    }
}
