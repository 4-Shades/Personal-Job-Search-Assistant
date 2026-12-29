package jobassistant.domain.job;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** URL equality for deduplication (SRS-18, assumption A4). */
@Tag("unit")
@Tag("SRS-18")
@Tag("V3")
@DisplayName("Job URLs")
class JobUrlsTest {

    private static String normalize(String url) {
        return JobUrls.normalize(URI.create(url));
    }

    @ParameterizedTest(name = "{0} equals {1}")
    @DisplayName("URLs differing only by scheme case, host case, trailing slash, fragment or utm_* parameters are equal")
    @CsvSource({
        "https://jobs.example.com/123, https://jobs.example.com/123/",
        "https://jobs.example.com/123, HTTPS://JOBS.Example.COM/123",
        "https://jobs.example.com/123, https://jobs.example.com/123#apply",
        "https://jobs.example.com/123, https://jobs.example.com/123?utm_source=feed&utm_medium=rss",
        "https://jobs.example.com/123?ref=7, https://jobs.example.com/123/?utm_campaign=x&ref=7#top",
        "https://jobs.example.com/123?ref=7, https://jobs.example.com/123?UTM_Source=feed&ref=7",
        "https://jobs.example.com, https://jobs.example.com/"
    })
    void equalUrls(String first, String second) {
        assertThat(normalize(second)).isEqualTo(normalize(first));
    }

    @ParameterizedTest(name = "{0} differs from {1}")
    @DisplayName("URLs differing by path or a meaningful query parameter are different")
    @CsvSource({
        "https://jobs.example.com/123, https://jobs.example.com/124",
        "https://jobs.example.com/jobs/Java, https://jobs.example.com/jobs/java",
        "https://jobs.example.com/view?id=1, https://jobs.example.com/view?id=2",
        "https://jobs.example.com/view?id=1, https://jobs.example.com/view",
        "https://jobs.example.com/123, https://careers.example.com/123"
    })
    void differentUrls(String first, String second) {
        assertThat(normalize(second)).isNotEqualTo(normalize(first));
    }

    @Test
    @DisplayName("the normalized form keeps the port and the remaining query in order")
    void normalizedForm() {
        assertThat(normalize("HTTPS://Jobs.Example.com:8443/a/b/?x=1&utm_source=s&y=2#frag"))
                .isEqualTo("https://jobs.example.com:8443/a/b?x=1&y=2");
    }

    @Test
    @DisplayName("a job's normalized URL is the normalized form of its URL, and not stated without one")
    void jobNormalizedUrl() {
        Job job = Job.builder().source("Manual").description("Build APIs.")
                .discoveredAt(java.time.Instant.EPOCH).url(URI.create("https://Jobs.example.com/1/")).build();

        assertThat(job.normalizedUrl()).hasValue("https://jobs.example.com/1");
        assertThat(job.withRequirements(job.requirements(), job.analysisState()).normalizedUrl())
                .hasValue("https://jobs.example.com/1");
        assertThat(Job.builder().source("Manual").description("Build APIs.").discoveredAt(java.time.Instant.EPOCH)
                .build().normalizedUrl()).isEmpty();
    }
}
