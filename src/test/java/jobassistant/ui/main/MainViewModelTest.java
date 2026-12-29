package jobassistant.ui.main;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Clock;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.OllamaStatus;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.StubDocumentReader;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.ui.AnalysisAdapters;
import jobassistant.ui.DiscoveryAdapters;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 3, after unlock: the Ollama banner and the Ollama settings (SRS-2, SRS-3). */
@Tag("unit")
@Tag("SRS-3")
@Tag("V14")
@DisplayName("Main view model")
class MainViewModelTest {

    private final VaultSession session = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final StubOllamaHealth health = StubOllamaHealth.modelMissing();

    private MainViewModel open() {
        MainViewModel model = new MainViewModel(session, new CheckOllama(health), StubDocumentReader.withText(""),
                new GitHubApiClient(new RecordingHttpGateway(), Clock.systemUTC()), Clock.systemDefaultZone(),
                DiscoveryAdapters.standard(new RecordingHttpGateway(), duration -> { }),
                new AnalysisAdapters((endpoint, description, attempt) -> {
                    throw new AssertionError("Opening the window must not call the model");
                }, Runnable::run), Runnable::run, Runnable::run);
        model.start();
        return model;
    }

    @Test
    @DisplayName("Scenario: the model has not been pulled: on opening, the banner says so with the pull command")
    void bannerShowsMissingModel() {
        MainViewModel model = open();

        assertThat(model.ollama().ready().get()).isFalse();
        assertThat(model.ollama().summary().get()).contains("llama3.2:3b is not installed");
        assertThat(model.ollama().steps()).contains("Run this command: ollama pull llama3.2:3b");
    }

    @Test
    @Tag("SRS-2")
    @DisplayName("Scenario: the Ollama address and model are configurable: saving stores them and checks there")
    void settingsAreSavedAndChecked() {
        MainViewModel model = open();
        health.answer(new OllamaStatus.Ready());

        model.ollama().address().set("http://127.0.0.1:11500");
        model.ollama().check();

        OllamaEndpoint expected = OllamaEndpoint.parse("http://127.0.0.1:11500", "llama3.2:3b");
        assertThat(session.transactions().inTransaction(session.settings()::ollamaEndpoint)).isEqualTo(expected);
        assertThat(health.checked()).last().isEqualTo(expected);
        assertThat(model.ollama().ready().get()).isTrue();
    }

    @Test
    @DisplayName("shows which data folder is open")
    void namesFolder() {
        assertThat(open().folderText()).isEqualTo("Vault: " + Path.of("data"));
    }
}
