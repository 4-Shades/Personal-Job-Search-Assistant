package jobassistant.ui.jobs;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.jobs.ManageJobs;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryDuplicateReviews;
import jobassistant.testfixtures.InMemoryJobRepository;
import jobassistant.testfixtures.SteppingClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 5 from the Jobs tab: paste, duplicate and possible duplicate (SRS-13, SRS-17 to SRS-19). */
@Tag("unit")
@Tag("SRS-13")
@DisplayName("Jobs view model")
class JobsViewModelTest {

    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    // 2026-12-29 23:30 UTC is already 2026-12-30 in Manila: the date found is the user's today.
    private final Clock clock = new SteppingClock(Instant.parse("2026-12-29T23:30:00Z"), MANILA);

    private final InMemoryJobRepository store = new InMemoryJobRepository();
    private final InMemoryDuplicateReviews reviews = new InMemoryDuplicateReviews();
    private final JobsViewModel model = new JobsViewModel(
            new ManageJobs(new ImmediateTransactions(), store, reviews),
            new JobIntake(new ImmediateTransactions(), store, reviews, clock), MANILA);

    private void paste(String url, String title, String company, String location) {
        model.startPaste();
        model.url().set(url);
        model.description().set("Build REST APIs in Java.");
        model.title().set(title);
        model.company().set(company);
        model.location().set(location);
        model.savePasted();
    }

    @Test
    @Tag("SRS-17")
    @Tag("SRS-22")
    @DisplayName("Scenario: adding a job by pasting: it is listed with source Manual, found today, unstated values marked")
    void pasteAJob() {
        model.load();

        paste("https://jobs.example.com/123", "", "", "");

        assertThat(model.rows()).hasSize(1);
        JobRow row = model.rows().getFirst();
        assertThat(row.title()).isEqualTo("Not stated");
        assertThat(row.company()).isEqualTo("Not stated");
        assertThat(row.location()).isEqualTo("Not stated");
        assertThat(row.deadline()).isEqualTo("Not stated");
        assertThat(row.source()).isEqualTo("Manual");
        assertThat(row.found()).isEqualTo("2026-12-30");
        assertThat(row.url()).isEqualTo("https://jobs.example.com/123");
        assertThat(model.selected().get()).isEqualTo(row);
        assertThat(model.message().get()).isEqualTo("Job saved.");
        assertThat(model.pasting().get()).isFalse();
        assertThat(model.url().get()).isEmpty();
    }

    @Test
    @Tag("SRS-18")
    @Tag("V3")
    @DisplayName("Scenario: the same URL is not duplicated: no new job, and the existing job is shown")
    void sameUrlShowsExisting() {
        paste("https://jobs.example.com/123", "Java Developer", "Acme Corp", "Manila");
        JobRow existing = model.rows().getFirst();
        model.selected().set(null);

        paste("https://jobs.example.com/123/", "", "", "");

        assertThat(model.rows()).hasSize(1);
        assertThat(model.selected().get()).isEqualTo(existing);
        assertThat(model.message().get()).isEqualTo(
                "This job is already saved: Java Developer at Acme Corp, found 2026-12-30. No new job was created.");
        assertThat(model.pasting().get()).isTrue();
    }

    @Test
    @Tag("SRS-19")
    @DisplayName("Scenario: same company, position and location: a second job is created and flagged")
    void possibleDuplicateIsFlagged() {
        paste("https://a.example/1", "Java Developer", "Acme Corp", "Manila");

        paste("https://b.example/9", "Java Developer", "Acme Corp", "Manila");

        assertThat(model.rows()).hasSize(2);
        JobRow second = model.selected().get();
        assertThat(second.url()).isEqualTo("https://b.example/9");
        assertThat(second.flag()).isEqualTo("Possible duplicate of Java Developer at Acme Corp, found 2026-12-30");
        assertThat(model.message().get()).isEqualTo("Job saved. It may be a duplicate of Java Developer at Acme Corp,"
                + " found 2026-12-30. Choose \"Not a duplicate\" or \"Merge\" below.");
        assertThat(model.canResolve().get()).isTrue();
        assertThat(model.rows().getFirst().flag()).isEmpty();
    }

    @Test
    @Tag("SRS-19")
    @DisplayName("\"Not a duplicate\" clears the flag and keeps both jobs")
    void notDuplicate() {
        paste("https://a.example/1", "Java Developer", "Acme Corp", "Manila");
        paste("https://b.example/9", "Java Developer", "Acme Corp", "Manila");

        model.notDuplicate();

        assertThat(model.rows()).hasSize(2).allSatisfy(row -> assertThat(row.flag()).isEmpty());
        assertThat(model.canResolve().get()).isFalse();
        assertThat(model.message().get()).isEqualTo("Kept both jobs.");
    }

    @Test
    @Tag("SRS-19")
    @DisplayName("\"Merge\" keeps the earlier job and selects it")
    void merge() {
        paste("https://a.example/1", "Java Developer", "Acme Corp", "Manila");
        paste("https://b.example/9", "Java Developer", "Acme Corp", "Manila");

        model.merge();

        assertThat(model.rows()).hasSize(1);
        assertThat(model.selected().get().url()).isEqualTo("https://a.example/1");
        assertThat(model.message().get()).isEqualTo("Merged into Java Developer at Acme Corp, found 2026-12-30.");
    }

    @Test
    @DisplayName("an invalid paste keeps what was typed and says what to fix")
    void invalidPaste() {
        paste("jobs.example.com/1", "Java Developer", "", "");

        assertThat(model.rows()).isEmpty();
        assertThat(model.message().get()).isEqualTo("Enter the job's web address, starting with http:// or https://");
        assertThat(model.url().get()).isEqualTo("jobs.example.com/1");
        assertThat(model.pasting().get()).isTrue();
    }

    @Test
    @DisplayName("loading lists stored jobs with their flags, and cancelling a paste clears the form")
    void loadAndCancel() {
        store.save(aJob().title("Java Developer").company("Acme Corp").location("Manila").build());

        model.load();
        model.startPaste();
        model.url().set("https://jobs.example.com/1");
        model.cancelPaste();

        assertThat(model.rows()).hasSize(1);
        assertThat(model.pasting().get()).isFalse();
        assertThat(model.url().get()).isEmpty();
    }
}
