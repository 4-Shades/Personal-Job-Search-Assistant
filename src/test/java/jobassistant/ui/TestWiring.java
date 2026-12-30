package jobassistant.ui;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.document.DocumentFileReader;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.infra.vault.FileSkipNotices;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.FakeDesktop;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.NoDraftWriter;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.wiring.AnalysisAdapters;
import jobassistant.wiring.DiscoveryAdapters;
import jobassistant.wiring.MatchingAdapters;

/**
 * Real vaults, config and document reader in temporary folders, a stub for Ollama, no file picked,
 * a GitHub and job sources that answer 404 to everything, no waiting between requests, no
 * language model, word-count vectors for retrieval, and work run on the calling thread.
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
                (owner, name) -> Optional.empty(),
                new GitHubApiClient(new RecordingHttpGateway(), Clock.systemUTC()),
                Clock.systemDefaultZone(),
                DiscoveryAdapters.standard(new RecordingHttpGateway(), duration -> { }),
                new AnalysisAdapters((endpoint, description, attempt) -> {
                    throw new LlmUnavailableException("No model in this test", null);
                }, new NoDraftWriter(), Set.of(), Runnable::run),
                new MatchingAdapters(new HashEmbeddingModel(), Runnable::run),
                new AutomationAdapters((period, task) -> () -> { }, Runnable::run, new FileSkipNotices()),
                new FakeDesktop().adapters());
    }
}
