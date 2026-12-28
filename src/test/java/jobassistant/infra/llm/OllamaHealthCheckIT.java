package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.OllamaStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The health check against a stand-in for Ollama's {@code GET /api/tags} on a loopback port
 * (TDD.md section 7, network rule). Real Ollama is checked by hand in the phase demo.
 */
@Tag("integration")
@Tag("SRS-3")
@Tag("V14")
@DisplayName("Ollama health check")
class OllamaHealthCheckIT {

    private static final String TAGS = """
            {"models":[{"name":"llama3.2:3b","model":"llama3.2:3b","size":2019393189},
                       {"name":"embeddinggemma:latest","model":"embeddinggemma:latest","size":621875108}]}
            """;

    private HttpServer server;
    private final AtomicReference<String> body = new AtomicReference<>(TAGS);
    private final AtomicReference<Integer> statusCode = new AtomicReference<>(200);
    private final AtomicReference<String> requestedPath = new AtomicReference<>();
    private final OllamaHealthCheck check = new OllamaHealthCheck(Duration.ofSeconds(2));

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requestedPath.set(exchange.getRequestURI().getPath());
            byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statusCode.get(), bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private OllamaEndpoint endpoint(String model) {
        return new OllamaEndpoint(URI.create("http://127.0.0.1:" + server.getAddress().getPort()), model);
    }

    @Test
    @Tag("SRS-2")
    @DisplayName("an installed model at the configured address is ready, checked with GET /api/tags")
    void ready() {
        assertThat(check.check(endpoint("llama3.2:3b"))).isEqualTo(new OllamaStatus.Ready());
        assertThat(requestedPath.get()).isEqualTo("/api/tags");
    }

    @Test
    @DisplayName("a model name without a tag matches the :latest tag, as in Ollama")
    void latestTag() {
        assertThat(check.check(endpoint("embeddinggemma"))).isEqualTo(new OllamaStatus.Ready());
    }

    @Test
    @DisplayName("a model that is not listed is missing, and the installed models are reported")
    void modelMissing() {
        OllamaStatus status = check.check(endpoint("qwen2.5:3b"));

        assertThat(status).isEqualTo(new OllamaStatus.ModelMissing(
                java.util.List.of("llama3.2:3b", "embeddinggemma:latest")));
    }

    @Test
    @DisplayName("nothing listening at the address is unreachable")
    void nothingListening() throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }

        OllamaStatus status = check.check(new OllamaEndpoint(URI.create("http://127.0.0.1:" + port), "llama3.2:3b"));

        assertThat(status).isInstanceOf(OllamaStatus.Unreachable.class);
    }

    @Test
    @DisplayName("an error answer is unreachable, with the HTTP status in the reason")
    void httpError() {
        statusCode.set(503);

        assertThat(check.check(endpoint("llama3.2:3b")))
                .isEqualTo(new OllamaStatus.Unreachable("Ollama answered with HTTP status 503"));
    }

    @Test
    @DisplayName("a server that is not Ollama is unreachable, not a crash")
    void notOllama() {
        body.set("<html><body>Hello</body></html>");

        assertThat(check.check(endpoint("llama3.2:3b")))
                .isEqualTo(new OllamaStatus.Unreachable("The server at this address did not answer like Ollama"));
    }
}
