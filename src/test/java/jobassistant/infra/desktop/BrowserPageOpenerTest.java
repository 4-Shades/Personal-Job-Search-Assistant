package jobassistant.infra.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import jobassistant.app.port.PageNotOpenedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("unit")
@Tag("SRS-48")
@DisplayName("Browser page opener")
class BrowserPageOpenerTest {

    private final List<URI> launched = new ArrayList<>();
    private final BrowserPageOpener opener = new BrowserPageOpener(launched::add);

    @ParameterizedTest
    @ValueSource(strings = {"https://jobs.example.com/apply?id=1", "HTTP://jobs.example.com/"})
    @DisplayName("a web page is handed to the system as it is")
    void webPage(String address) {
        opener.open(URI.create(address));

        assertThat(launched).containsExactly(URI.create(address));
    }

    @ParameterizedTest
    @ValueSource(strings = {"file:///C:/Windows/System32/calc.exe", "ms-settings:privacy", "mailto:jobs@example.com",
        "/apply", "https:opaque"})
    @DisplayName("any other address is refused, because it could start a program")
    void otherAddress(String address) {
        assertThatThrownBy(() -> opener.open(URI.create(address))).isInstanceOf(PageNotOpenedException.class);

        assertThat(launched).isEmpty();
    }

    @Test
    @DisplayName("a browser that does not start is reported with the address")
    void failure() {
        BrowserPageOpener broken = new BrowserPageOpener(address -> {
            throw new IOException("no browser");
        });

        assertThatThrownBy(() -> broken.open(URI.create("https://jobs.example.com/1")))
                .isInstanceOf(PageNotOpenedException.class).hasMessageContaining("https://jobs.example.com/1");
    }
}
