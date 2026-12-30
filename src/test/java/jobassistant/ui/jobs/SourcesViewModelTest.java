package jobassistant.ui.jobs;

import static jobassistant.testfixtures.FakeJobSource.page;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import jobassistant.app.discovery.DiscoverJobs;
import jobassistant.app.discovery.ManageSources;
import jobassistant.app.jobs.JobIntake;
import jobassistant.domain.source.SourceKind;
import jobassistant.testfixtures.FakeJobSource;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryDuplicateReviews;
import jobassistant.testfixtures.InMemoryJobRepository;
import jobassistant.testfixtures.InMemorySourceRepository;
import jobassistant.testfixtures.MutableClock;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.RecordingSleeper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 5 from the Jobs tab: the source list and "Run discovery now" (SRS-14, SRS-15). */
@Tag("unit")
@Tag("SRS-14")
@DisplayName("Sources view model")
class SourcesViewModelTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-29T09:00:00Z"), ZoneOffset.UTC);
    private final RecordingHttpGateway http = new RecordingHttpGateway();
    private final InMemorySourceRepository repository = new InMemorySourceRepository();
    private final InMemoryJobRepository jobs = new InMemoryJobRepository();
    private final List<String> refreshed = new ArrayList<>();
    private final SourcesViewModel model = new SourcesViewModel(
            new ManageSources(new ImmediateTransactions(), repository),
            new DiscoverJobs(new ImmediateTransactions(), repository, List.of(new FakeJobSource(SourceKind.RSS)), http,
                    new JobIntake(new ImmediateTransactions(), jobs, new InMemoryDuplicateReviews(), clock), clock,
                    new RecordingSleeper(clock))::run,
            Runnable::run, Runnable::run, clock.getZone(), () -> refreshed.add("jobs"));

    private void addSource(String name, String url, boolean permitted) {
        model.name().set(name);
        model.kind().set(SourceKind.RSS);
        model.url().set(url);
        model.permitted().set(permitted);
        model.add();
    }

    @Test
    @DisplayName("Scenario: the source list records permission: an added permitted source is listed as permitted")
    void addPermitted() {
        model.load();

        addSource("Example RSS", "https://feeds.example.com/jobs.rss", true);

        assertThat(model.sources()).extracting(SourceRow::label)
                .containsExactly("Example RSS: RSS or Atom feed, permitted, at most 1 request every 5 s");
        assertThat(model.message().get()).isEqualTo("Added Example RSS.");
        assertThat(model.name().get()).isEmpty();
        assertThat(model.permitted().get()).isFalse();
        assertThat(model.interval().get()).isEqualTo("5");
    }

    @Test
    @DisplayName("a source not marked permitted says so, and its permission can be changed and it can be removed")
    void changePermission() {
        addSource("Unlisted Board", "https://unlisted.example.net/jobs", false);
        assertThat(model.sources().getFirst().label()).contains("not permitted, never fetched");
        model.selected().set(model.sources().getFirst());
        assertThat(model.permitLabel().get()).isEqualTo("Mark permitted");

        model.togglePermitted();
        assertThat(model.sources().getFirst().entry().permitted()).isTrue();
        assertThat(model.permitLabel().get()).isEqualTo("Mark not permitted");

        model.remove();
        assertThat(model.sources()).isEmpty();
    }

    @Test
    @DisplayName("a source that cannot be added says why and keeps what was typed")
    void invalid() {
        addSource("Example RSS", "feeds.example.com/jobs.rss", true);

        assertThat(model.sources()).isEmpty();
        assertThat(model.message().get()).isEqualTo("Enter the source's web address, starting with http:// or https://");
        assertThat(model.url().get()).isEqualTo("feeds.example.com/jobs.rss");
    }

    @Test
    @Tag("SRS-15")
    @Tag("V6")
    @DisplayName("running discovery logs each source, refreshes the job list, and never asks an unpermitted source")
    void runDiscovery() {
        addSource("Example RSS", "https://feeds.example.com/jobs.rss", true);
        addSource("Unlisted Board", "https://unlisted.example.net/jobs", false);
        http.page("https://feeds.example.com/jobs.rss", "text/plain",
                page("rss-1|Java Developer|Acme Corp|Manila|https://jobs.example.com/1|Build APIs."));

        model.runDiscovery();

        assertThat(model.log()).containsExactly(
                "Run at 2026-12-29 09:00: 1 new job",
                "Example RSS: 1 new job",
                "Unlisted Board: Skipped: not marked as permitted");
        assertThat(http.requestedUris()).containsExactly("https://feeds.example.com/jobs.rss");
        assertThat(refreshed).containsExactly("jobs");
        assertThat(model.running().get()).isFalse();
        assertThat(jobs.all()).hasSize(1);
    }

    @Test
    @DisplayName("with no sources, discovery asks for one first")
    void noSources() {
        model.runDiscovery();

        assertThat(model.message().get()).isEqualTo("Add a job source first.");
        assertThat(model.log()).isEmpty();
    }
}
