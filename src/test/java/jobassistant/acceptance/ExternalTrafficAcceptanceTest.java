package jobassistant.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import jobassistant.testfixtures.FakeOllama;
import jobassistant.testfixtures.ImportFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * V8: the whole journey in a process of its own, with the real HTTP clients. The Java runtime
 * records every address written to, so a library's own traffic would be seen as well.
 */
@Tag("acceptance")
@Tag("SRS-86")
@Tag("V8")
@DisplayName("External traffic")
class ExternalTrafficAcceptanceTest {

    @TempDir
    Path root;

    @Test
    @DisplayName("candidate data goes to Ollama only, and the one other address is the permitted source")
    void onlyOllama() throws Exception {
        List<String> received = new CopyOnWriteArrayList<>();
        HttpServer site = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        site.createContext("/", exchange -> {
            received.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
                    + exchange.getRequestHeaders().entrySet() + " "
                    + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        site.start();
        try (FakeOllama ollama = new FakeOllama(M1Journey.EXTRACTION)) {
            int feed = site.getAddress().getPort();
            try (AppProcess app = AppProcess.start(root, JourneyProcess.class, ollama.address(),
                    "http://127.0.0.1:" + feed + "/jobs.xml")) {
                assertThat(app.output().lines().filter(line -> line.startsWith("SENT "))).containsExactlyInAnyOrder(
                        "SENT 127.0.0.1:" + ollama.port(), "SENT 127.0.0.1:" + feed);
                assertThat(app.openPorts()).as("SRS-84, while it works").isEmpty();
            }
            assertThat(ollama.requests().toString()).contains(ImportFixtures.PHRASE)
                    .doesNotContain(M1Journey.EMAIL, "912 345 6789");
        } finally {
            site.stop(0);
        }
        assertThat(received).singleElement().asString().startsWith("GET /jobs.xml ")
                .doesNotContain(M1Journey.PRIVATE);
    }
}
