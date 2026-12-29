package jobassistant.infra.discovery;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import jobassistant.app.port.ParsedPage;
import jobassistant.domain.job.Listing;
import jobassistant.domain.source.SourceKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** A permitted career page is read from its schema.org JobPosting data (SRS-4, SRS-17). Fixture is synthetic. */
@Tag("integration")
@Tag("SRS-4")
@Tag("SRS-17")
@DisplayName("Career page job source")
class CareerPageJobSourceIT {

    private static final URI PAGE = URI.create("https://careers.example.com/careers");

    private final CareerPageJobSource source = new CareerPageJobSource();

    @Test
    @DisplayName("each JobPosting becomes a listing; links resolve against the page; broken data is skipped")
    void jobPostings() {
        ParsedPage page = source.read("Acme Careers", PAGE, RssJobSourceIT.resource("/careers/example-careers.html"));

        assertThat(source.kind()).isEqualTo(SourceKind.CAREER_PAGE);
        assertThat(page.listings()).hasSize(2);
        Listing backend = page.listings().getFirst();
        assertThat(backend.source()).isEqualTo("Acme Careers");
        assertThat(backend.sourceJobId()).isEqualTo("AC-100");
        assertThat(backend.title()).isEqualTo("Backend Developer");
        assertThat(backend.company()).isEqualTo("Acme Corp");
        assertThat(backend.location()).isEqualTo("Manila, PH");
        assertThat(backend.url()).isEqualTo("https://careers.example.com/careers/backend-developer");
        assertThat(backend.deadline()).isEqualTo("2027-01-31");
        assertThat(backend.description()).isEqualTo("Build services in Java.\n\nHybrid, 3 days on site.");
        Listing frontend = page.listings().get(1);
        assertThat(frontend.sourceJobId()).isEqualTo("AC-101");
        assertThat(frontend.company()).isEqualTo("Acme Corp");
        assertThat(frontend.location()).isEqualTo("Cebu City");
        assertThat(frontend.url()).isNull();
        assertThat(page.nextPage()).hasValue(URI.create("https://careers.example.com/careers?page=2"));
    }

    @Test
    @DisplayName("a page without JobPosting data gives no listings, and is not an error")
    void noPostings() {
        ParsedPage page = source.read("Acme Careers", PAGE, "<html><body><h1>Jobs</h1><a href=\"/x\">x</a></body></html>");

        assertThat(page.listings()).isEmpty();
        assertThat(page.nextPage()).isEmpty();
    }
}
