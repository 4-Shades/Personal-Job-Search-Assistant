package jobassistant.infra.discovery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import jobassistant.app.port.ParsedPage;
import jobassistant.app.port.UnreadablePageException;
import jobassistant.domain.job.Listing;
import jobassistant.domain.source.SourceKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** RSS and Atom feeds parse into listings with the SRS-17 fields (SRS-4). Fixtures are synthetic. */
@Tag("integration")
@Tag("SRS-4")
@Tag("SRS-17")
@DisplayName("RSS job source")
class RssJobSourceIT {

    private final RssJobSource source = new RssJobSource();

    static String resource(String path) {
        try (InputStream in = RssJobSourceIT.class.getResourceAsStream(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("a fixture RSS feed gives one listing per item, the repeated item included for intake to drop")
    void rssFeed() {
        ParsedPage page = source.read("Example RSS", URI.create("https://feeds.example.com/jobs.rss"),
                resource("/feeds/example-rss.xml"));

        assertThat(source.kind()).isEqualTo(SourceKind.RSS);
        List<Listing> listings = page.listings();
        assertThat(listings).hasSize(3);
        Listing java = listings.getFirst();
        assertThat(java.source()).isEqualTo("Example RSS");
        assertThat(java.sourceJobId()).isEqualTo("rss-991");
        assertThat(java.title()).isEqualTo("Java Developer");
        assertThat(java.company()).isEqualTo("Acme Corp");
        assertThat(java.location()).isEqualTo("Manila");
        assertThat(java.url()).isEqualTo("https://jobs.example.com/123");
        assertThat(java.description()).isEqualTo("Build REST APIs in Java 17.\n\nSpring Boot\nSQL");
        assertThat(java.deadline()).isNull();
        Listing qa = listings.get(1);
        assertThat(qa.company()).isEqualTo("Example Co");
        assertThat(qa.location()).isNull();
        assertThat(qa.sourceJobId()).isEqualTo("https://jobs.example.com/124");
        assertThat(page.nextPage()).isEmpty();
    }

    @Test
    @DisplayName("an Atom feed is read too, with its next page")
    void atomFeed() {
        ParsedPage page = source.read("Example Atom", URI.create("https://feeds.example.com/jobs.atom"),
                resource("/feeds/example-atom.xml"));

        Listing analyst = page.listings().getFirst();
        assertThat(analyst.title()).isEqualTo("Data Analyst");
        assertThat(analyst.company()).isEqualTo("Quokka Analytics");
        assertThat(analyst.sourceJobId()).isEqualTo("urn:example:job:7");
        assertThat(analyst.url()).isEqualTo("https://jobs.example.com/7");
        assertThat(analyst.description()).isEqualTo("Analyse data with SQL.");
        assertThat(page.nextPage()).hasValue(URI.create("https://feeds.example.com/jobs.atom?page=2"));
    }

    @Test
    @DisplayName("something that is not a feed cannot be read")
    void notAFeed() {
        assertThatThrownBy(() -> source.read("Example RSS", URI.create("https://feeds.example.com/jobs.rss"),
                "<html><body>Hello</body></html>"))
                .isInstanceOf(UnreadablePageException.class)
                .hasMessage("The page could not be read as an RSS or Atom feed");
    }

    @Test
    @DisplayName("a feed with a DOCTYPE is refused, so it cannot pull in outside files")
    void noDoctype() {
        String hostile = """
                <?xml version="1.0"?>
                <!DOCTYPE rss [<!ENTITY xxe SYSTEM "file:///C:/Windows/win.ini">]>
                <rss version="2.0"><channel><title>t</title><link>https://a.example/</link><description>d</description>
                <item><title>&xxe;</title><link>https://a.example/1</link><description>x</description></item>
                </channel></rss>
                """;

        assertThatThrownBy(() -> source.read("Example RSS", URI.create("https://a.example/feed"), hostile))
                .isInstanceOf(UnreadablePageException.class);
    }
}
