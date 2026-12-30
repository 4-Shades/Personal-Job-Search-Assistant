package jobassistant.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.VaultSession;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.FakeOllama;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** BDD.md section 12, "No listening port". The headless run joins in phase 22, when it exists. */
@Tag("integration")
@Tag("SRS-84")
@Tag("SRS-91")
@Tag("V8")
@DisplayName("Listening ports")
class NoListeningPortIT {

    @TempDir
    Path root;

    @Test
    @DisplayName("the started and unlocked application listens on no port")
    void none() throws Exception {
        try (FakeOllama ollama = new FakeOllama("")) {
            try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(root.resolve("data"),
                    VaultFixture.PASSPHRASE.toCharArray())) {
                session.transactions().run(() -> session.settings()
                        .saveOllamaEndpoint(OllamaEndpoint.parse(ollama.address(), "llama3.2:3b")));
            }
            new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(root.resolve("data"));

            try (AppProcess app = AppProcess.start(root, WindowProcess.class)) {
                assertThat(ollama.requests()).as("the application is running and asked Ollama").isNotEmpty();
                assertThat(app.openPorts()).isEmpty();
            }
        }
    }

    @Test
    @DisplayName("control: a process that does listen is seen")
    void control() throws Exception {
        try (AppProcess listening = AppProcess.start(root, Listening.class)) {
            assertThat(listening.openPorts()).hasSize(1);
        }
    }

    static final class Listening {

        public static void main(String[] args) throws Exception {
            try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
                AppProcess.readyAndWait();
            }
        }
    }
}
