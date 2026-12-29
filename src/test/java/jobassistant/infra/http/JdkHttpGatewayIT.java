package jobassistant.infra.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import jobassistant.app.port.HttpCall;
import jobassistant.app.port.HttpFailureException;
import jobassistant.app.port.HttpReply;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The java.net.http adapter against a local server. The server exists only in this test (SRS-84). */
@Tag("integration")
@DisplayName("JDK HTTP gateway")
class JdkHttpGatewayIT {

    private HttpServer server;
    private final AtomicReference<String> receivedHeader = new AtomicReference<>();
    private final JdkHttpGateway gateway = new JdkHttpGateway(Duration.ofSeconds(2), Duration.ofSeconds(5));

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/hello", exchange -> {
            receivedHeader.set(exchange.getRequestHeaders().getFirst("X-Test"));
            byte[] body = "h\u00e9llo".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("X-RateLimit-Remaining", "41");
            exchange.sendResponseHeaders(203, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.createContext("/moved", exchange -> {
            exchange.getResponseHeaders().add("Location", "/hello");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    @Test
    @DisplayName("sends the headers and returns status, headers in lower case, and the body as UTF-8")
    void roundTrip() {
        HttpReply reply = gateway.send(HttpCall.get(uri("/hello"), Map.of("X-Test", "yes")));

        assertThat(receivedHeader.get()).isEqualTo("yes");
        assertThat(reply.status()).isEqualTo(203);
        assertThat(reply.body()).isEqualTo("h\u00e9llo");
        assertThat(reply.header("x-ratelimit-remaining")).hasValue("41");
        assertThat(reply.header("X-RATELIMIT-REMAINING")).hasValue("41");
    }

    @Test
    @Tag("SRS-16")
    @DisplayName("the discovery gateway returns a redirect instead of following it, so a login redirect can be seen")
    void noRedirects() {
        JdkHttpGateway discovery = JdkHttpGateway.withoutRedirects(Duration.ofSeconds(2), Duration.ofSeconds(5));

        HttpReply reply = discovery.send(HttpCall.get(uri("/moved"), Map.of()));

        assertThat(reply.status()).isEqualTo(302);
        assertThat(reply.header("Location")).hasValue("/hello");
        assertThat(gateway.send(HttpCall.get(uri("/moved"), Map.of())).status()).isEqualTo(203);
    }

    @Test
    @DisplayName("nothing listening is a failure, not a reply")
    void refused() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }

        assertThatThrownBy(() -> gateway.send(HttpCall.get(URI.create("http://127.0.0.1:" + closedPort + "/"), Map.of())))
                .isInstanceOf(HttpFailureException.class);
    }
}
