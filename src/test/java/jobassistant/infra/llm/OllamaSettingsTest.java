package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;

import jobassistant.app.port.OllamaEndpoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** SRS-2: LLM requests use the configured address and model. */
@Tag("unit")
@Tag("SRS-2")
@DisplayName("Ollama settings")
class OllamaSettingsTest {

    @Test
    @DisplayName("LLM requests go to the configured address with the configured model")
    void fromEndpoint() {
        OllamaSettings settings = OllamaSettings.from(OllamaEndpoint.parse("http://127.0.0.1:11500", "qwen2.5:3b"));

        assertThat(settings.baseUrl()).isEqualTo("http://127.0.0.1:11500");
        assertThat(settings.modelName()).isEqualTo("qwen2.5:3b");
        assertThat(settings.temperature()).isEqualTo(OllamaSettings.defaults().temperature());
        assertThat(settings.seed()).isEqualTo(OllamaSettings.defaults().seed());
    }
}
