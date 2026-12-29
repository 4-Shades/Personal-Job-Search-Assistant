package jobassistant.testfixtures;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import jobassistant.app.port.JobSource;
import jobassistant.app.port.ParsedPage;
import jobassistant.app.port.UnreadablePageException;
import jobassistant.domain.job.Listing;
import jobassistant.domain.source.SourceKind;

/**
 * Reads a simple test format, so a scripted reply says what a page holds. One listing per line,
 * {@code id|title|company|location|url|description}; a line {@code NEXT <url>} names the next
 * page; a body of {@code BROKEN} cannot be read.
 */
public final class FakeJobSource implements JobSource {

    private final SourceKind kind;

    public FakeJobSource(SourceKind kind) {
        this.kind = kind;
    }

    /** A body with these listings, made from {@code id|title|company|location|url|description} rows. */
    public static String page(String... rows) {
        return String.join("\n", rows);
    }

    @Override
    public SourceKind kind() {
        return kind;
    }

    @Override
    public ParsedPage read(String sourceName, URI page, String body) {
        if (body.strip().equals("BROKEN")) {
            throw new UnreadablePageException("The page could not be read as a test feed");
        }
        List<Listing> listings = new ArrayList<>();
        Optional<URI> next = Optional.empty();
        for (String line : body.split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            if (line.startsWith("NEXT ")) {
                next = Optional.of(page.resolve(line.substring(5).strip()));
                continue;
            }
            String[] f = line.split("\\|", -1);
            listings.add(new Listing(sourceName, f[0], f[1], f[2], f[3], f[4], f[5], null));
        }
        return new ParsedPage(listings, next);
    }
}
