package jobassistant.infra.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import jobassistant.app.port.LoginStart.LoginStartException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What Windows is asked to do; the real registry is not touched. */
@Tag("SRS-61")
@DisplayName("Starting at login on Windows")
class WindowsLoginStartTest {

    @TempDir
    Path folder;

    private final List<List<String>> asked = new ArrayList<>();
    private int answer;

    private WindowsLoginStart start(boolean windows, List<String> arguments) {
        return new WindowsLoginStart(windows, "HKCU\\Test", "C:\\Program Files\\app.exe", folder.resolve("start.args"),
                arguments, command -> {
                    asked.add(command);
                    return answer;
                });
    }

    @Test
    @DisplayName("Scenario: enabling registers the installed application for this user, and disabling takes it out")
    void installed() {
        WindowsLoginStart login = start(true, List.of());

        login.enable(true);
        assertThat(asked).containsExactly(List.of("add", "HKCU\\Test", "/v", "PersonalJobSearchAssistant", "/t",
                "REG_SZ", "/d", "\\\"C:\\Program Files\\app.exe\\\"", "/f"));
        assertThat(login.enabled()).isTrue();
        asked.clear();
        login.enable(false);

        assertThat(asked).last().isEqualTo(List.of("delete", "HKCU\\Test", "/v", "PersonalJobSearchAssistant", "/f"));
        assertThat(folder).isEmptyDirectory();
    }

    @Test
    @DisplayName("without an installer, Java gets its arguments from a file, which goes when it is switched off")
    void java() throws Exception {
        WindowsLoginStart login = start(true, List.of("-Dx=a \"b\"", "-cp", "C:\\lib dir\\a.jar", "Main"));

        login.enable(true);
        assertThat(asked.getFirst().get(7)).endsWith(" \\\"@" + folder.resolve("start.args") + "\\\"");
        assertThat(Files.readAllLines(folder.resolve("start.args")))
                .containsExactly("\"-Dx=a \\\"b\\\"\"", "\"-cp\"", "\"C:\\\\lib dir\\\\a.jar\"", "\"Main\"");
        login.enable(false);
        assertThat(folder).isEmptyDirectory();
    }

    @Test
    @DisplayName("a refusal is reported, and other systems are not supported")
    void refused() {
        answer = 1;
        assertThat(start(true, List.of()).enabled()).isFalse();
        assertThatThrownBy(() -> start(true, List.of()).enable(true)).isInstanceOf(LoginStartException.class);
        start(true, List.of()).enable(false);

        asked.clear();
        assertThat(start(false, List.of()).supported()).isFalse();
        assertThat(start(false, List.of()).enabled()).isFalse();
        assertThatThrownBy(() -> start(false, List.of()).enable(true)).hasMessageContaining("Windows only");
        assertThat(asked).isEmpty();
    }
}
