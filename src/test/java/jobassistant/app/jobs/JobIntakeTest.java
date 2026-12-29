package jobassistant.app.jobs;

import static jobassistant.testfixtures.ListingBuilder.aListing;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.Listing;
import jobassistant.domain.job.MergedIdentity;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryDuplicateReviews;
import jobassistant.testfixtures.InMemoryJobRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 5: adding jobs with no duplicates (SRS-13, SRS-17 to SRS-19). */
@Tag("unit")
@Tag("SRS-92")
@DisplayName("Job intake")
class JobIntakeTest {

    private static final Instant NOW = Instant.parse("2026-12-29T09:30:00Z");

    private final InMemoryJobRepository store = new InMemoryJobRepository();
    private final InMemoryDuplicateReviews reviews = new InMemoryDuplicateReviews();
    private final JobIntake intake = new JobIntake(new ImmediateTransactions(), store, reviews,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    @Tag("SRS-13")
    @Tag("SRS-17")
    @DisplayName("Scenario: adding a job by pasting saves it with source Manual, found now")
    void pasting() {
        IntakeOutcome outcome = intake.accept(
                Listing.pasted("https://jobs.example.com/123", "Build REST APIs in Java.", "", "", "", ""));

        Job saved = ((IntakeOutcome.Saved) outcome).job();
        assertThat(store.all()).containsExactly(saved);
        assertThat(saved.source()).isEqualTo("Manual");
        assertThat(saved.discoveredAt()).isEqualTo(NOW);
        assertThat(saved.title()).isEmpty();
        assertThat(((IntakeOutcome.Saved) outcome).possibleDuplicateOf()).isEmpty();
    }

    @Test
    @Tag("SRS-18")
    @Tag("V3")
    @DisplayName("the same listing imported twice yields one job")
    void sameListingTwiceYieldsOneJob() {
        Listing listing = aListing().source("Example RSS", "rss-991").build();

        IntakeOutcome first = intake.accept(listing);
        IntakeOutcome second = intake.accept(listing);

        assertThat(store.all()).hasSize(1);
        assertThat(second).isEqualTo(new IntakeOutcome.Duplicate(((IntakeOutcome.Saved) first).job()));
    }

    @Test
    @Tag("SRS-18")
    @Tag("V3")
    @DisplayName("Scenario: the same URL from a different source is not duplicated, and the existing job is shown")
    void sameUrl() {
        IntakeOutcome first = intake.accept(aListing().source("Example RSS", "rss-1")
                .url("https://jobs.example.com/123").build());

        IntakeOutcome pasted = intake.accept(aListing().url("https://jobs.example.com/123/").title("Other").build());

        assertThat(store.all()).hasSize(1);
        assertThat(pasted).isInstanceOf(IntakeOutcome.Duplicate.class);
        assertThat(((IntakeOutcome.Duplicate) pasted).existing()).isEqualTo(((IntakeOutcome.Saved) first).job());
    }

    @Test
    @Tag("SRS-19")
    @DisplayName("Scenario: same company, position and location is saved and flagged, not merged")
    void possibleDuplicate() {
        Job first = ((IntakeOutcome.Saved) intake.accept(aListing().url("https://a.example/1").build())).job();

        IntakeOutcome second = intake.accept(aListing().url("https://b.example/9").build());

        assertThat(store.all()).hasSize(2);
        assertThat(((IntakeOutcome.Saved) second).possibleDuplicateOf()).containsExactly(first);
    }

    @Test
    @DisplayName("a listing merged into another job earlier is a duplicate of that job")
    void mergedIdentity() {
        Job kept = ((IntakeOutcome.Saved) intake.accept(aListing().build())).job();
        reviews.recordMerged(new MergedIdentity(kept.id(), "Example RSS", Optional.of("rss-7"), Optional.empty()));

        assertThat(intake.accept(aListing().source("Example RSS", "rss-7").url("https://c.example/2").build()))
                .isEqualTo(new IntakeOutcome.Duplicate(kept));
    }

    @Test
    @DisplayName("an invalid listing is rejected with the reason and nothing is saved")
    void rejected() {
        assertThat(intake.accept(aListing().url("jobs.example.com/1").build()))
                .isEqualTo(new IntakeOutcome.Rejected("Enter the job's web address, starting with http:// or https://"));
        assertThat(intake.accept(aListing().description("").build()))
                .isEqualTo(new IntakeOutcome.Rejected("Paste the job description"));
        assertThat(store.all()).isEmpty();
    }
}
