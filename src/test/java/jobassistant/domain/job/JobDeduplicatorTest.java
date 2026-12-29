package jobassistant.domain.job;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** TDD.md test list 6.3: duplicates are not stored (SRS-18), near-duplicates are flagged (SRS-19). */
@Tag("unit")
@Tag("SRS-92")
@DisplayName("Job deduplicator")
class JobDeduplicatorTest {

    private final JobDeduplicator deduplicator = new JobDeduplicator();

    private static Job acme(String url) {
        return aJob().title("Java Developer").company("Acme Corp").location("Manila").url(url).build();
    }

    @Nested
    @Tag("SRS-18")
    @Tag("V3")
    @DisplayName("duplicates")
    class Duplicates {

        @Test
        @DisplayName("same source and source identifier is a duplicate")
        void sameSourceId() {
            Job stored = aJob().source("Example RSS", "rss-991").title("Java Developer").build();
            Job again = aJob().source("Example RSS", "rss-991").title("Java Developer (updated)").build();

            assertThat(deduplicator.findDuplicate(again, List.of(stored), List.of()))
                    .hasValue(new Duplicate(stored.id(), Duplicate.Reason.SAME_SOURCE_ID));
        }

        @Test
        @DisplayName("the same source identifier from another source is not a duplicate by that rule")
        void sameIdOtherSource() {
            Job stored = aJob().source("Example RSS", "991").build();
            Job other = aJob().source("Other Board", "991").build();

            assertThat(deduplicator.findDuplicate(other, List.of(stored), List.of())).isEmpty();
        }

        @Test
        @DisplayName("the same normalized URL from a different source is a duplicate")
        void sameUrlOtherSource() {
            Job stored = aJob().source("Example RSS", "rss-1").url("https://jobs.example.com/123").build();
            Job pasted = aJob().url("https://jobs.example.com/123/").build();

            assertThat(deduplicator.findDuplicate(pasted, List.of(stored), List.of()))
                    .hasValue(new Duplicate(stored.id(), Duplicate.Reason.SAME_URL));
        }

        @Test
        @DisplayName("a different URL is not a duplicate")
        void differentUrl() {
            Job stored = aJob().url("https://jobs.example.com/123").build();

            assertThat(deduplicator.findDuplicate(aJob().url("https://jobs.example.com/124").build(),
                    List.of(stored), List.of())).isEmpty();
        }

        @Test
        @DisplayName("a listing merged away earlier counts as a duplicate of the job it was merged into")
        void mergedAway() {
            Job kept = acme("https://a.example/1");
            MergedIdentity merged = new MergedIdentity(kept.id(), "Example RSS", Optional.of("rss-7"),
                    Optional.of("https://b.example/9"));

            assertThat(deduplicator.findDuplicate(aJob().source("Example RSS", "rss-7").build(), List.of(kept),
                    List.of(merged))).hasValue(new Duplicate(kept.id(), Duplicate.Reason.SAME_SOURCE_ID));
            assertThat(deduplicator.findDuplicate(aJob().url("https://B.example/9/").build(), List.of(kept),
                    List.of(merged))).hasValue(new Duplicate(kept.id(), Duplicate.Reason.SAME_URL));
        }

        @Test
        @DisplayName("a listing with no URL and no source identifier falls back to the possible-duplicate check only")
        void noIdentifiers() {
            Job stored = aJob().title("Java Developer").company("Acme Corp").location("Manila").build();
            Job bare = aJob().title("Java Developer").company("Acme Corp").location("Manila").build();

            assertThat(deduplicator.findDuplicate(bare, List.of(stored), List.of())).isEmpty();
            assertThat(deduplicator.possibleDuplicatesOf(bare, List.of(stored), Set.of())).containsExactly(stored);
        }
    }

    @Nested
    @Tag("SRS-19")
    @DisplayName("possible duplicates")
    class PossibleDuplicates {

        @Test
        @DisplayName("same company, position and location with a different URL is flagged as a possible duplicate")
        void sameCompanyPositionLocation() {
            Job first = acme("https://a.example/1");
            Job second = acme("https://b.example/9");

            assertThat(deduplicator.findDuplicate(second, List.of(first), List.of())).isEmpty();
            assertThat(deduplicator.possibleDuplicatesOf(second, List.of(first), Set.of())).containsExactly(first);
        }

        @Test
        @DisplayName("company, position and location compare case-insensitively with collapsed whitespace")
        void caseAndWhitespace() {
            Job first = acme("https://a.example/1");
            Job second = aJob().title("JAVA  developer").company("acme corp").location("MANILA")
                    .url("https://b.example/9").build();

            assertThat(deduplicator.possibleDuplicatesOf(second, List.of(first), Set.of())).containsExactly(first);
        }

        @Test
        @DisplayName("same company and position in a different location is not flagged")
        void otherLocation() {
            Job first = acme("https://a.example/1");
            Job cebu = aJob().title("Java Developer").company("Acme Corp").location("Cebu").build();

            assertThat(deduplicator.possibleDuplicatesOf(cebu, List.of(first), Set.of())).isEmpty();
        }

        @Test
        @DisplayName("a job that does not state its company, position or location is not flagged")
        void notStatedIsNotAMatch() {
            Job noLocation = aJob().title("Java Developer").company("Acme Corp").build();
            Job noLocationEither = aJob().title("Java Developer").company("Acme Corp").build();

            assertThat(deduplicator.possibleDuplicatesOf(noLocationEither, List.of(noLocation), Set.of())).isEmpty();
        }

        @Test
        @DisplayName("a flag the user dismissed as \"Not a duplicate\" is not raised again for that pair")
        void dismissedPair() {
            Job first = acme("https://a.example/1");
            Job second = acme("https://b.example/9");
            Job third = acme("https://c.example/3");
            Set<JobPair> dismissed = Set.of(JobPair.of(second.id(), first.id()));

            assertThat(deduplicator.possibleDuplicatesOf(second, List.of(first), dismissed)).isEmpty();
            assertThat(deduplicator.possibleDuplicatesOf(third, List.of(first, second), dismissed))
                    .containsExactly(first, second);
        }

        @Test
        @DisplayName("a job is never its own possible duplicate")
        void notItself() {
            Job first = acme("https://a.example/1");

            assertThat(deduplicator.possibleDuplicatesOf(first, List.of(first), Set.of())).isEmpty();
        }

        @Test
        @DisplayName("the list of flags marks the later job as the possible duplicate of the earlier one")
        void flags() {
            Job first = aJob().title("Java Developer").company("Acme Corp").location("Manila")
                    .discoveredAt(Instant.parse("2026-12-20T08:00:00Z")).build();
            Job second = aJob().title("Java Developer").company("Acme Corp").location("Manila")
                    .discoveredAt(Instant.parse("2026-12-21T08:00:00Z")).build();
            Job other = aJob().title("Designer").company("Acme Corp").location("Manila").build();

            assertThat(deduplicator.flags(List.of(second, other, first), Set.of()))
                    .containsExactly(new DuplicateFlag(second, first));
            assertThat(deduplicator.flags(List.of(second, first), Set.of(JobPair.of(first.id(), second.id()))))
                    .isEmpty();
        }
    }

    @Test
    @DisplayName("a pair is the same whichever job comes first, and a job cannot pair with itself")
    void pairs() {
        JobId a = JobId.random();
        JobId b = JobId.random();

        assertThat(JobPair.of(a, b)).isEqualTo(JobPair.of(b, a));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> JobPair.of(a, a))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
