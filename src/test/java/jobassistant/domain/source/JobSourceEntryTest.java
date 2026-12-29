package jobassistant.domain.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A job source records whether it permits automated access, and how often it may be asked (SRS-14, SRS-83). */
@Tag("unit")
@Tag("SRS-14")
@DisplayName("Job source entry")
class JobSourceEntryTest {

    private static JobSourceEntry source(String name, String url, boolean permitted, Duration interval) {
        return new JobSourceEntry(SourceId.random(), name, SourceKind.RSS, URI.create(url), permitted, interval);
    }

    @Test
    @DisplayName("holds the name, kind, address, permission and minimum interval, trimmed")
    void holdsFields() {
        JobSourceEntry entry = source("  Example RSS ", "https://feeds.example.com/jobs.rss", true,
                Duration.ofSeconds(5));

        assertThat(entry.name()).isEqualTo("Example RSS");
        assertThat(entry.permitted()).isTrue();
        assertThat(entry.minInterval()).isEqualTo(Duration.ofSeconds(5));
        assertThat(entry.withPermitted(false).permitted()).isFalse();
        assertThat(entry.withPermitted(false).id()).isEqualTo(entry.id());
    }

    @ParameterizedTest(name = "refuses \"{0}\"")
    @DisplayName("the address must be http or https with a host")
    @ValueSource(strings = {"ftp://feeds.example.com/a", "file:///C:/feed.xml", "feeds.example.com/jobs"})
    void badUrl(String url) {
        assertThatThrownBy(() -> source("Example RSS", url, true, Duration.ofSeconds(5)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Enter the source's web address, starting with http:// or https://");
    }

    @Test
    @DisplayName("the minimum interval is 1 second to 1 hour")
    void intervalRange() {
        assertThatThrownBy(() -> source("A", "https://a.example/", true, Duration.ofMillis(999)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The time between requests must be 1 to 3600 seconds");
        assertThatThrownBy(() -> source("A", "https://a.example/", true, Duration.ofSeconds(3601)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(source("A", "https://a.example/", true, Duration.ofHours(1)).minInterval())
                .isEqualTo(Duration.ofHours(1));
    }

    @Test
    @DisplayName("a blank name, or the name used for pasted jobs, is refused")
    void names() {
        assertThatThrownBy(() -> source(" ", "https://a.example/", true, Duration.ofSeconds(5)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The source name must not be blank");
        assertThatThrownBy(() -> source("manual", "https://a.example/", true, Duration.ofSeconds(5)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("\"Manual\" is the source of pasted jobs. Choose another name");
    }
}
