package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.RequirementReader.Reply;
import jobassistant.testfixtures.ExtractionReplies;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** What goes over the wire to Ollama, and which failures mean it is unavailable (SRS-3, SRS-25). */
@Tag("integration")
@DisplayName("Ollama requirement reader")
class OllamaRequirementReaderIT {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private volatile int status = 200;
    private volatile String body;
    private volatile Duration delay = Duration.ZERO;

    @BeforeEach
    void start() throws IOException {
        body = JSON.writeValueAsString(Map.of("model", "test", "created_at", "2026-12-29T00:00:00Z", "done", true,
                "message", Map.of("role", "assistant", "content", ExtractionReplies.VALID)));
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/api/chat", exchange -> {
            requests.add(JSON.readTree(exchange.getRequestBody()));
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private OllamaEndpoint endpoint() {
        return new OllamaEndpoint(URI.create("http://127.0.0.1:" + server.getAddress().getPort()), "test:1b");
    }

    @Test
    @Tag("SRS-25")
    @DisplayName("a request carries the model, the schema and bounded output, and no tools")
    void request() {
        Reply reply = new OllamaRequirementReader().read(endpoint(), ExtractionReplies.DESCRIPTION, 1);

        assertThat(reply).isInstanceOf(Reply.Valid.class);
        JsonNode request = requests.getFirst();
        assertThat(request.path("model").asText()).isEqualTo("test:1b");
        assertThat(request.path("format").path("required").size()).isEqualTo(9);
        assertThat(request.path("tools").size()).isZero();
        assertThat(request.path("options").path("temperature").asDouble()).isZero();
        assertThat(request.path("options").path("seed").asInt()).isEqualTo(42);
        assertThat(request.path("options").path("num_predict").asInt()).isPositive();
    }

    @Test
    @Tag("SRS-23")
    @DisplayName("a retry changes the seed and temperature, or the model would repeat the same invalid output")
    void retryDiffers() {
        var reader = new OllamaRequirementReader();

        reader.read(endpoint(), ExtractionReplies.DESCRIPTION, 1);
        reader.read(endpoint(), ExtractionReplies.DESCRIPTION, 2);
        reader.read(endpoint(), ExtractionReplies.DESCRIPTION, 3);

        assertThat(requests).extracting(r -> r.path("options").path("seed").asInt()).doesNotHaveDuplicates();
        assertThat(requests.get(1).path("options").path("temperature").asDouble()).isPositive();
        assertThat(requests.get(2).path("format").path("required").size()).isEqualTo(9);
        assertThat(requests.get(2).path("options").path("num_ctx").asInt()).isEqualTo(8192);
    }

    @Test
    @DisplayName("a very long description is cut to what the model can read, and the reply says so")
    void longDescription() {
        String description = ExtractionReplies.DESCRIPTION + "word ".repeat(20_000) + "THE-END";

        Reply reply = new OllamaRequirementReader().read(endpoint(), description, 1);

        assertThat(reply).isInstanceOfSatisfying(Reply.Valid.class,
                valid -> assertThat(valid.wholeDescription()).isFalse());
        String user = requests.getFirst().path("messages").get(1).path("content").asText();
        assertThat(user).doesNotContain("THE-END").contains("</job_description>")
                .hasSizeLessThan(OllamaRequirementReader.MAX_DESCRIPTION + 1_000);
    }

    @Test
    @Tag("SRS-3")
    @DisplayName("nothing listening at the address means Ollama is unavailable")
    void connectionRefused() throws IOException {
        int free;
        try (ServerSocket socket = new ServerSocket(0)) {
            free = socket.getLocalPort();
        }
        var nowhere = new OllamaEndpoint(URI.create("http://127.0.0.1:" + free), "test:1b");

        assertThatThrownBy(() -> new OllamaRequirementReader().read(nowhere, "Java", 1))
                .isInstanceOf(LlmUnavailableException.class)
                .hasMessage("Ollama did not answer at http://127.0.0.1:" + free
                        + ". Start Ollama, then analyze the job again.");
    }

    @Test
    @Tag("SRS-3")
    @DisplayName("a missing model is reported with the pull command")
    void modelMissing() {
        status = 404;
        body = "{\"error\":\"model 'test:1b' not found\"}";

        assertThatThrownBy(() -> new OllamaRequirementReader().read(endpoint(), "Java", 1))
                .isInstanceOf(LlmUnavailableException.class)
                .hasMessage("The model test:1b is not installed. Run this command: ollama pull test:1b");
    }

    @Test
    @Tag("SRS-3")
    @DisplayName("an error or no answer in time means Ollama is unavailable, not that the output is invalid")
    void errorAndTimeout() {
        status = 500;
        assertThatThrownBy(() -> new OllamaRequirementReader().read(endpoint(), "Java", 1))
                .isInstanceOf(LlmUnavailableException.class).hasMessageContaining("reported an error");

        status = 200;
        delay = Duration.ofSeconds(2);
        var impatient = new OllamaRequirementReader(settings -> OllamaRequirementReader.chatModel(
                new OllamaSettings(settings.baseUrl(), settings.modelName(), Duration.ofMillis(300),
                        settings.temperature(), settings.seed(), settings.contextWindow())));
        assertThatThrownBy(() -> impatient.read(endpoint(), "Java", 1))
                .isInstanceOf(LlmUnavailableException.class).hasMessageContaining("did not finish in time");
    }
}
