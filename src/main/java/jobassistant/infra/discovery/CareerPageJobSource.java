package jobassistant.infra.discovery;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.StringJoiner;
import jobassistant.app.port.JobSource;
import jobassistant.app.port.ParsedPage;
import jobassistant.domain.job.Listing;
import jobassistant.domain.source.SourceKind;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * A permitted career page (SRS-4), read from its schema.org {@code JobPosting} data in
 * {@code application/ld+json} blocks: the published, machine-readable form that job search
 * engines read too. Page layout is not scraped. A block that is not valid JSON is skipped. A
 * {@code <link rel="next">} or {@code <a rel="next">} names the next page.
 */
public final class CareerPageJobSource implements JobSource {

    private final ObjectMapper json = new ObjectMapper();

    @Override
    public SourceKind kind() {
        return SourceKind.CAREER_PAGE;
    }

    @Override
    public ParsedPage read(String sourceName, URI page, String body) {
        Document document = Jsoup.parse(body, page.toString());
        List<Listing> listings = new ArrayList<>();
        for (Element script : document.select("script[type=application/ld+json]")) {
            JsonNode root;
            try {
                root = json.readTree(script.data());
            } catch (JsonProcessingException e) {
                continue;
            }
            collect(root, sourceName, page, listings);
        }
        Optional<URI> next = document.select("link[rel=next][href], a[rel=next][href]").stream()
                .map(link -> link.absUrl("href"))
                .filter(href -> !href.isBlank())
                .map(URI::create)
                .findFirst();
        return new ParsedPage(listings, next);
    }

    private static void collect(JsonNode node, String sourceName, URI page, List<Listing> listings) {
        if (node == null) {
            return;
        }
        if (node.isArray()) {
            node.forEach(item -> collect(item, sourceName, page, listings));
            return;
        }
        if (!node.isObject()) {
            return;
        }
        if (isJobPosting(node)) {
            listings.add(listing(node, sourceName, page));
        }
        collect(node.get("@graph"), sourceName, page, listings);
    }

    private static boolean isJobPosting(JsonNode node) {
        JsonNode type = node.get("@type");
        if (type == null) {
            return false;
        }
        if (type.isArray()) {
            for (JsonNode each : type) {
                if ("JobPosting".equals(each.asText())) {
                    return true;
                }
            }
            return false;
        }
        return "JobPosting".equals(type.asText());
    }

    private static Listing listing(JsonNode posting, String sourceName, URI page) {
        String url = text(posting.get("url"));
        if (url != null) {
            try {
                url = page.resolve(url).toString();
            } catch (IllegalArgumentException e) {
                url = null;
            }
        }
        String deadline = text(posting.get("validThrough"));
        if (deadline != null && deadline.length() >= 10) {
            deadline = deadline.substring(0, 10);
        }
        return new Listing(sourceName, identifier(posting.get("identifier")), line(text(posting.get("title"))),
                name(posting.get("hiringOrganization")), location(posting.get("jobLocation")), url,
                HtmlText.toText(text(posting.get("description"))), deadline);
    }

    private static String identifier(JsonNode identifier) {
        if (identifier == null) {
            return null;
        }
        return identifier.isObject() ? text(identifier.get("value")) : text(identifier);
    }

    private static String name(JsonNode organization) {
        if (organization == null) {
            return null;
        }
        return line(organization.isObject() ? text(organization.get("name")) : text(organization));
    }

    /** The first place: its address parts, or the address or name as written. */
    private static String location(JsonNode jobLocation) {
        JsonNode place = jobLocation != null && jobLocation.isArray() ? jobLocation.get(0) : jobLocation;
        if (place == null) {
            return null;
        }
        if (!place.isObject()) {
            return line(text(place));
        }
        JsonNode address = place.get("address");
        if (address == null) {
            return line(text(place.get("name")));
        }
        if (!address.isObject()) {
            return line(text(address));
        }
        StringJoiner parts = new StringJoiner(", ");
        for (String field : List.of("addressLocality", "addressRegion", "addressCountry")) {
            JsonNode value = address.get(field);
            String part = value != null && value.isObject() ? text(value.get("name")) : text(value);
            if (part != null) {
                parts.add(part);
            }
        }
        return parts.length() == 0 ? null : line(parts.toString());
    }

    private static String line(String value) {
        return value == null ? null : HtmlText.line(value);
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull() || node.isContainerNode()) {
            return null;
        }
        String value = node.asText().strip();
        return value.isEmpty() ? null : value;
    }
}
