package jobassistant.domain.job;

import static jobassistant.testfixtures.ListingBuilder.aListing;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A listing, pasted or fetched, becomes the SRS-17 fields, with "not stated" for what is missing (SRS-22). */
@Tag("unit")
@Tag("SRS-17")
@DisplayName("Listing normalizer")
class ListingNormalizerTest {

    private static final Instant FOUND = Instant.parse("2026-12-29T09:30:00Z");

    private final ListingNormalizer normalizer = new ListingNormalizer();

    @Test
    @Tag("SRS-13")
    @DisplayName("a pasted description and URL become a Manual job found now, with everything else not stated")
    void pastedJob() {
        Job job = normalizer.normalize(
                Listing.pasted("https://jobs.example.com/123", "Build REST APIs in Java.", "", "", "", ""), FOUND);

        assertThat(job.source()).isEqualTo(Listing.MANUAL_SOURCE).isEqualTo("Manual");
        assertThat(job.url()).hasValue(URI.create("https://jobs.example.com/123"));
        assertThat(job.description()).isEqualTo("Build REST APIs in Java.");
        assertThat(job.discoveredAt()).isEqualTo(FOUND);
        assertThat(job.sourceJobId()).isEmpty();
    }

    @Test
    @Tag("SRS-22")
    @DisplayName("blank or missing title, company, location, URL and deadline are recorded as not stated")
    void missingValuesAreNotStated() {
        Job job = normalizer.normalize(aListing().title("  ").company(null).location("\t").url(" ").deadline("")
                .build(), FOUND);

        assertThat(job.title()).isEmpty();
        assertThat(job.company()).isEmpty();
        assertThat(job.location()).isEmpty();
        assertThat(job.url()).isEmpty();
        assertThat(job.deadline()).isEmpty();
    }

    @Test
    @DisplayName("each one-line field is trimmed, with runs of spaces, tabs and line breaks made one space")
    void oneLineFieldsAreCleaned() {
        Job job = normalizer.normalize(aListing().title("  Java \t Developer\n").company("Acme   Corp")
                .location(" Manila ,\r\n Philippines ").source(" Example   RSS ", " rss-991 ").build(), FOUND);

        assertThat(job.title()).hasValue("Java Developer");
        assertThat(job.company()).hasValue("Acme Corp");
        assertThat(job.location()).hasValue("Manila , Philippines");
        assertThat(job.source()).isEqualTo("Example RSS");
        assertThat(job.sourceJobId()).hasValue("rss-991");
    }

    @Test
    @DisplayName("the description keeps its line breaks, without Windows line ends or control characters")
    void descriptionIsCleaned() {
        Job job = normalizer.normalize(aListing().description("  Duties:\r\n- Build APIs\u0007\r\n\r\nApply now.  ")
                .build(), FOUND);

        assertThat(job.description()).isEqualTo("Duties:\n- Build APIs\n\nApply now.");
    }

    @Test
    @DisplayName("a deadline written as YYYY-MM-DD is kept as a date")
    void deadline() {
        assertThat(normalizer.normalize(aListing().deadline(" 2027-01-31 ").build(), FOUND).deadline())
                .hasValue(LocalDate.of(2027, 1, 31));
    }

    @Test
    @DisplayName("a deadline in another form is refused with the form to use")
    void badDeadline() {
        assertThatThrownBy(() -> normalizer.normalize(aListing().deadline("31/01/2027").build(), FOUND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Enter the deadline as YYYY-MM-DD, for example 2027-01-31");
    }

    @Test
    @DisplayName("an empty description is refused")
    void descriptionRequired() {
        assertThatThrownBy(() -> normalizer.normalize(aListing().description(" \n ").build(), FOUND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Paste the job description");
    }

    @ParameterizedTest(name = "refuses \"{0}\"")
    @DisplayName("a URL must be a web address starting with http:// or https://")
    @ValueSource(strings = {"jobs.example.com/123", "ftp://jobs.example.com/1", "file:///C:/jobs.txt",
        "javascript:alert(1)", "https://", "https://jobs example.com/1"})
    void badUrl(String url) {
        assertThatThrownBy(() -> normalizer.normalize(aListing().url(url).build(), FOUND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Enter the job's web address, starting with http:// or https://");
    }

    @Test
    @DisplayName("a URL longer than 2000 characters is refused")
    void longUrl() {
        assertThatThrownBy(() -> normalizer.normalize(
                aListing().url("https://jobs.example.com/" + "a".repeat(2000)).build(), FOUND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The URL must not be longer than 2000 characters");
    }

    @Test
    @DisplayName("a title longer than the field allows is refused")
    void longTitle() {
        assertThatThrownBy(() -> normalizer.normalize(aListing().title("T".repeat(301)).build(), FOUND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The title must not be longer than 300 characters");
    }
}
