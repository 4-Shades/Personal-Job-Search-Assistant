package jobassistant.app.port;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The configurable Ollama address and model name (SRS-2). */
@Tag("unit")
@Tag("SRS-2")
@DisplayName("Ollama endpoint")
class OllamaEndpointTest {

    @Test
    @DisplayName("defaults to http://localhost:11434 and llama3.2:3b")
    void defaults() {
        assertThat(OllamaEndpoint.defaults().address()).isEqualTo(URI.create("http://localhost:11434"));
        assertThat(OllamaEndpoint.defaults().model()).isEqualTo("llama3.2:3b");
    }

    @Test
    @DisplayName("accepts another address and model, trimmed and without a trailing slash")
    void parsesInput() {
        OllamaEndpoint endpoint = OllamaEndpoint.parse(" http://127.0.0.1:11500/ ", " qwen2.5:3b ");

        assertThat(endpoint.address()).isEqualTo(URI.create("http://127.0.0.1:11500"));
        assertThat(endpoint.model()).isEqualTo("qwen2.5:3b");
    }

    @ParameterizedTest(name = "\"{0}\": {1}")
    @DisplayName("an unusable address is refused with a message for the user")
    @CsvSource(delimiter = '|', value = {
        "localhost:11434      | The Ollama address must start with http:// or https://",
        "ftp://localhost      | The Ollama address must start with http:// or https://",
        "http:///ollama       | The Ollama address must include a host, such as localhost",
        "http://local host    | The Ollama address is not a valid web address",
    })
    void refusesBadAddress(String address, String message) {
        assertThatThrownBy(() -> OllamaEndpoint.parse(address, "llama3.2:3b"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(message);
    }

    @Test
    @DisplayName("a blank model name, or one with spaces, is refused")
    void refusesBadModel() {
        assertThatThrownBy(() -> OllamaEndpoint.parse("http://localhost:11434", " "))
                .hasMessage("The model name must not be blank");
        assertThatThrownBy(() -> OllamaEndpoint.parse("http://localhost:11434", "llama 3"))
                .hasMessage("The model name must not contain spaces");
    }
}
