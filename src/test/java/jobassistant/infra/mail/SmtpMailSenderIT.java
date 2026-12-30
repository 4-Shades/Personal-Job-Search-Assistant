package jobassistant.infra.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import javax.net.ssl.SSLContext;
import jobassistant.app.port.MailFailedException;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.MailSettings.Security;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Against a server on a loopback port with real encryption (SRS-6, SRS-85). */
@Tag("integration")
@Tag("SRS-6")
@Tag("SRS-85")
@DisplayName("Sending email")
class SmtpMailSenderIT {

    @TempDir
    static Path folder;
    private static SSLContext trusted;

    @BeforeAll
    static void certificate() throws Exception {
        trusted = FakeSmtpServer.tlsFor(folder, "localhost");
    }

    private static void send(FakeSmtpServer server, Security security, SSLContext trust, String password) {
        new SmtpMailSender(trust.getSocketFactory()).send(new MailSettings(true, "localhost", server.port(), security,
                "alex@example.com", "alex"), password, "Job discovery failed", "The run of 06:05 failed.");
    }

    @ParameterizedTest
    @EnumSource
    @DisplayName("an email reaches the server over an encrypted connection, without this computer's name")
    void sent(Security security) throws Exception {
        try (var server = new FakeSmtpServer(trusted, security == Security.TLS, true)) {
            send(server, security, trusted, FakeSmtpServer.PASSWORD);

            assertThat(server.lines()).contains("EHLO localhost", "MAIL FROM:<alex@example.com>",
                    "RCPT TO:<alex@example.com>", "Subject: Job discovery failed", "The run of 06:05 failed.");
            assertThat(String.join("\n", server.lines()))
                    .doesNotContainIgnoringCase(InetAddress.getLocalHost().getHostName())
                    .doesNotContain(System.getProperty("user.name") + "@");
        }
    }

    @Test
    @DisplayName("a server without encryption gets no user name, password or text")
    void noStartTls() throws Exception {
        try (var server = new FakeSmtpServer(trusted, false, false)) {
            assertThatThrownBy(() -> send(server, Security.STARTTLS, trusted, FakeSmtpServer.PASSWORD))
                    .isInstanceOf(MailFailedException.class).hasMessageStartingWith("No secure connection");
            assertThat(server.lines()).noneMatch(line -> line.startsWith("AUTH") || line.startsWith("MAIL"));
        }
    }

    @ParameterizedTest
    @EnumSource
    @DisplayName("a server that cannot prove its name gets nothing either")
    void wrongServer(Security security) throws Exception {
        SSLContext other = FakeSmtpServer.tlsFor(folder, "other-" + security.name().toLowerCase() + ".example.com");
        try (var server = new FakeSmtpServer(other, security == Security.TLS, true)) {
            assertThatThrownBy(() -> send(server, security, trusted, FakeSmtpServer.PASSWORD)).as("unknown certificate")
                    .isInstanceOf(MailFailedException.class).hasMessageStartingWith("No secure connection");
            assertThatThrownBy(() -> send(server, security, other, FakeSmtpServer.PASSWORD)).as("another name")
                    .isInstanceOf(MailFailedException.class).hasMessageStartingWith("No secure connection");
            assertThat(server.lines()).noneMatch(line -> line.startsWith("AUTH") || line.startsWith("MAIL"));
        }
    }

    @Test
    @DisplayName("a refused password and a server that is not there are told apart, without showing the password")
    void reasons() throws Exception {
        try (var server = new FakeSmtpServer(trusted, true, false)) {
            assertThatThrownBy(() -> send(server, Security.TLS, trusted, "wrong secret"))
                    .hasMessageStartingWith("The mail server refused the user name or password")
                    .hasMessageNotContaining("wrong secret");
        }
        int free;
        try (ServerSocket socket = new ServerSocket(0)) {
            free = socket.getLocalPort();
        }
        assertThatThrownBy(() -> new SmtpMailSender().send(new MailSettings(true, "127.0.0.1", free, Security.TLS,
                "alex@example.com", "alex"), "x", "s", "t")).hasMessage("The mail server could not be reached");
    }
}
