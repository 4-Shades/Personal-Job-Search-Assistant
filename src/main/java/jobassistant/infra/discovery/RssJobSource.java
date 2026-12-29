package jobassistant.infra.discovery;

import com.rometools.rome.feed.synd.SyndCategory;
import com.rometools.rome.feed.synd.SyndContent;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.feed.synd.SyndLink;
import com.rometools.rome.feed.synd.SyndPerson;
import com.rometools.rome.io.FeedException;
import com.rometools.rome.io.SyndFeedInput;
import java.io.StringReader;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import jobassistant.app.port.JobSource;
import jobassistant.app.port.ParsedPage;
import jobassistant.app.port.UnreadablePageException;
import jobassistant.domain.job.Listing;
import jobassistant.domain.source.SourceKind;

/**
 * RSS and Atom feeds with Rome (SRS-4). Per item: the title; the link as URL; the guid or Atom id
 * as source identifier; the description or content as plain text; the company from a category
 * with domain "company", else the author; the location from a category with domain "location".
 * A feed states no deadline. An Atom {@code rel="next"} link names the next page. DOCTYPEs are
 * refused, so a feed cannot pull in outside files.
 */
public final class RssJobSource implements JobSource {

    @Override
    public SourceKind kind() {
        return SourceKind.RSS;
    }

    @Override
    public ParsedPage read(String sourceName, URI page, String body) {
        SyndFeed feed;
        try {
            SyndFeedInput input = new SyndFeedInput();
            input.setAllowDoctypes(false);
            feed = input.build(new StringReader(body));
        } catch (FeedException | IllegalArgumentException e) {
            throw new UnreadablePageException("The page could not be read as an RSS or Atom feed", e);
        }
        List<Listing> listings = new ArrayList<>();
        for (SyndEntry entry : feed.getEntries()) {
            String link = resolve(page, entry.getLink());
            String id = blankToNull(entry.getUri());
            listings.add(new Listing(sourceName, id != null ? id : link, HtmlText.line(entry.getTitle()),
                    company(entry), category(entry, "location"), link, description(entry), null));
        }
        Optional<URI> next = feed.getLinks().stream()
                .filter(l -> "next".equalsIgnoreCase(l.getRel()))
                .map(SyndLink::getHref)
                .map(href -> resolve(page, href))
                .filter(href -> href != null)
                .map(URI::create)
                .findFirst();
        return new ParsedPage(listings, next);
    }

    private static String company(SyndEntry entry) {
        String fromCategory = category(entry, "company");
        if (fromCategory != null) {
            return fromCategory;
        }
        String author = blankToNull(entry.getAuthor());
        if (author == null && !entry.getAuthors().isEmpty()) {
            SyndPerson first = entry.getAuthors().getFirst();
            author = blankToNull(first.getName());
        }
        return author == null ? null : HtmlText.line(author);
    }

    private static String category(SyndEntry entry, String domain) {
        for (SyndCategory category : entry.getCategories()) {
            String taxonomy = category.getTaxonomyUri();
            if (taxonomy != null && taxonomy.strip().toLowerCase(Locale.ROOT).equals(domain)) {
                return blankToNull(HtmlText.line(category.getName()));
            }
        }
        return null;
    }

    private static String description(SyndEntry entry) {
        SyndContent description = entry.getDescription();
        if (description != null && description.getValue() != null && !description.getValue().isBlank()) {
            return HtmlText.toText(description.getValue());
        }
        StringBuilder text = new StringBuilder();
        for (SyndContent content : entry.getContents()) {
            if (content.getValue() != null) {
                text.append(HtmlText.toText(content.getValue())).append("\n\n");
            }
        }
        return text.toString().strip();
    }

    private static String resolve(URI page, String href) {
        String value = blankToNull(href);
        if (value == null) {
            return null;
        }
        try {
            return page.resolve(value).toString();
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
