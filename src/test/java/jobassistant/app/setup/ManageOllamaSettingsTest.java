package jobassistant.app.setup;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.VaultSession;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.StubOllamaHealth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 3: "The Ollama address and model are configurable" (SRS-2). */
@Tag("usecase")
@Tag("SRS-2")
@DisplayName("Manage Ollama settings")
class ManageOllamaSettingsTest {

    private static final OllamaEndpoint OTHER = OllamaEndpoint.parse("http://127.0.0.1:11500", "llama3.2:3b");

    private final VaultSession session = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final StubOllamaHealth health = StubOllamaHealth.ready();
    private final ManageOllamaSettings settings = new ManageOllamaSettings(session, new CheckOllama(health));

    @Test
    @DisplayName("a new vault uses the default address and model")
    void defaults() {
        assertThat(settings.current()).isEqualTo(OllamaEndpoint.defaults());
    }

    @Test
    @DisplayName("saving a new address and model stores them and checks Ollama there")
    void saveStoresAndChecks() {
        OllamaGuidance guidance = settings.save(OTHER);

        assertThat(settings.current()).isEqualTo(OTHER);
        assertThat(health.checked()).containsExactly(OTHER);
        assertThat(guidance.ready()).isTrue();
    }

    @Test
    @Tag("SRS-3")
    @DisplayName("checking uses the stored address and model")
    void checkUsesStored() {
        settings.save(OTHER);

        settings.check();

        assertThat(health.checked()).containsExactly(OTHER, OTHER);
    }
}
