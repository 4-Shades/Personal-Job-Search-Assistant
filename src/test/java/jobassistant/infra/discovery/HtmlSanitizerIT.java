package jobassistant.infra.discovery;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.Listing;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * BDD.md "Fetched HTML is sanitized before display" (SRS-88): a hostile listing goes through each
 * reader and intake into a real vault, and what is stored, and so shown, is plain text.
 */
@Tag("integration")
@Tag("SRS-88")
@DisplayName("Fetched HTML")
class HtmlSanitizerIT {

    @TempDir
    Path root;

    static Stream<Arguments> readers() throws Exception {
        String html = RssJobSourceIT.resource("/html/hostile-listing.html");
        String rss = """
                <?xml version="1.0"?>
                <rss version="2.0"><channel><title>t</title><link>https://a.example/</link><description>d</description>
                <item><title>Java &lt;script&gt;alert('title body')&lt;/script&gt;Developer</title>
                <link>https://a.example/1</link><description><![CDATA[%s]]></description></item></channel></rss>
                """.formatted(html);
        String posting = new ObjectMapper().writeValueAsString(Map.of("@context", "https://schema.org",
                "@type", "JobPosting", "title", "Java <script>alert('title body')</script>Developer",
                "description", html, "url", "https://a.example/1"));
        // Inside a page's script element, "</" is written "<\/".
        String page = "<html><body><script type=\"application/ld+json\">" + posting.replace("</", "<\\/")
                + "</script></body></html>";
        URI address = URI.create("https://a.example/jobs");
        return Stream.of(
                Arguments.of("RSS feed", new RssJobSource().read("Feed", address, rss).listings()),
                Arguments.of("career page", new CareerPageJobSource().read("Page", address, page).listings()));
    }

    @ParameterizedTest(name = "from a {0}")
    @MethodSource("readers")
    @DisplayName("is stored without scripts, event attributes, javascript: links or trackers, keeping its text")
    void storedAsPlainText(String name, List<Listing> listings) {
        assertThat(listings).hasSize(1);
        Job stored;
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(root.resolve("data"),
                VaultFixture.PASSPHRASE.toCharArray())) {
            new JobIntake(session.transactions(), session.jobs(), session.duplicates(), Clock.systemUTC())
                    .accept(listings.getFirst());
            stored = session.transactions().inTransaction(session.jobs()::findAll).getFirst();
        }

        assertThat(stored.title()).contains("Java Developer");
        assertThat(stored.description())
                .contains("Build REST APIs in Java 17.", "Spring Boot", "SQL details", "Apply by 2027-01-31.")
                .doesNotContain("script body", "onerror", "onclick", "onload", "javascript:", "tracker.example",
                        "frame body", "svg text", "comment body", "<", "alert(");
    }

    @Test
    @DisplayName("a javascript: address is refused as a job's URL")
    void scriptAddress() {
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(root.resolve("data"),
                VaultFixture.PASSPHRASE.toCharArray())) {
            new JobIntake(session.transactions(), session.jobs(), session.duplicates(), Clock.systemUTC())
                    .accept(Listing.pasted("javascript:alert(1)", "Java", "", "", "", ""));

            assertThat(session.transactions().inTransaction(session.jobs()::findAll)).isEmpty();
        }
    }
}
