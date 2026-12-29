package jobassistant.infra.index;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.model.embedding.onnx.bgesmallenv15q.BgeSmallEnV15QuantizedEmbeddingModel;
import java.io.IOException;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The in-process model works, and loading it contacts nothing (SRS-86, decision 0011). */
@Tag("integration")
@DisplayName("In-process embedding model")
class BgeEmbeddingModelIT {

    @Test
    @Tag("SRS-31")
    @DisplayName("gives similar texts similar vectors")
    void embeds() {
        List<float[]> vectors = new BgeEmbeddingModel().embedAll(List.of("PostgreSQL", "Postgres", "welding"));

        assertThat(vectors).hasSize(3).allSatisfy(vector -> assertThat(vector).hasSize(384));
        assertThat(dot(vectors.get(0), vectors.get(1))).isGreaterThan(dot(vectors.get(0), vectors.get(2)) + 0.1);
        assertThat(new BgeEmbeddingModel().embedAll(List.of())).isEmpty();
    }

    /** The library probes a cloud address once per process, so each case needs a process of its own. */
    @Test
    @Tag("SRS-86")
    @Tag("V8")
    @DisplayName("loading it attempts no connection, while the plain library does")
    void contactsNothing() throws Exception {
        Process plain = start("plain");
        Process ours = start("ours");

        assertThat(output(plain)).as("control: the library's telemetry is seen by this test")
                .contains("DONE").contains("CONTACTED http://169.254.169.254");
        assertThat(output(ours)).contains("DONE").doesNotContain("CONTACTED");
    }

    private static Process start(String which) throws IOException {
        return new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--enable-native-access=ALL-UNNAMED", "-cp", System.getProperty("java.class.path"),
                Child.class.getName(), which).redirectErrorStream(true).start();
    }

    private static String output(Process process) throws Exception {
        String text = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor(60, TimeUnit.SECONDS)).isTrue();
        return text;
    }

    private static double dot(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    /** Loads the model with every outgoing connection reported and blocked. */
    static final class Child {

        public static void main(String[] args) {
            URL.setURLStreamHandlerFactory(protocol -> !protocol.startsWith("http") ? null : new URLStreamHandler() {
                @Override
                protected URLConnection openConnection(URL url) throws IOException {
                    System.out.println("CONTACTED " + url);
                    throw new IOException("Blocked by the test");
                }

                @Override
                protected URLConnection openConnection(URL url, Proxy proxy) throws IOException {
                    return openConnection(url);
                }
            });
            if (args[0].equals("ours")) {
                new BgeEmbeddingModel().embedAll(List.of("Java"));
            } else {
                new BgeSmallEnV15QuantizedEmbeddingModel().embed("Java");
            }
            System.out.println("DONE");
        }
    }
}
