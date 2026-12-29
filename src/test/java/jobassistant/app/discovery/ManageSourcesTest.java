package jobassistant.app.discovery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;
import jobassistant.domain.source.SourceKind;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemorySourceRepository;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 5: the source list records permission (SRS-14). Only the user marks a source permitted. */
@Tag("unit")
@Tag("SRS-14")
@DisplayName("Managing job sources")
class ManageSourcesTest {

    private final InMemorySourceRepository repository = new InMemorySourceRepository();
    private final ManageSources manage = new ManageSources(new ImmediateTransactions(), repository);

    @Test
    @DisplayName("Scenario: a source added and marked permitted is listed as permitted")
    void addPermitted() {
        JobSourceEntry added = manage.add("Example RSS", SourceKind.RSS, "https://feeds.example.com/jobs.rss", true,
                "5", UserEditFixture.token());

        assertThat(manage.all()).containsExactly(added);
        assertThat(added.permitted()).isTrue();
        assertThat(added.minInterval()).isEqualTo(Duration.ofSeconds(5));
        assertThat(added.url()).isEqualTo(URI.create("https://feeds.example.com/jobs.rss"));
    }

    @Test
    @DisplayName("the permission can be changed later, and a source can be removed")
    void changeAndRemove() {
        JobSourceEntry added = manage.add("Example RSS", SourceKind.RSS, "https://feeds.example.com/jobs.rss", false,
                "", UserEditFixture.token());
        assertThat(added.minInterval()).isEqualTo(ManageSources.DEFAULT_INTERVAL);

        assertThat(manage.setPermitted(added.id(), true, UserEditFixture.token()).permitted()).isTrue();
        manage.remove(added.id());

        assertThat(manage.all()).isEmpty();
    }

    @Test
    @DisplayName("names are unique without regard to case")
    void uniqueNames() {
        manage.add("Example RSS", SourceKind.RSS, "https://feeds.example.com/a", true, "5", UserEditFixture.token());

        assertThatThrownBy(() -> manage.add("example rss", SourceKind.RSS, "https://feeds.example.com/b", true, "5",
                UserEditFixture.token()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A source named \"example rss\" is already in the list");
    }

    @Test
    @DisplayName("the time between requests must be a whole number of seconds")
    void intervalText() {
        assertThatThrownBy(() -> manage.add("A", SourceKind.RSS, "https://a.example/", true, "five",
                UserEditFixture.token()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The time between requests must be 1 to 3600 seconds");
    }

    @Test
    @DisplayName("changing a source that is gone is reported")
    void missing() {
        assertThatThrownBy(() -> manage.setPermitted(SourceId.random(), true, UserEditFixture.token()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("That source is no longer in the list");
    }
}
