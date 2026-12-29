package jobassistant.app.port;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.job.Listing;

/** The listings on one page of a source, and the next page if the source names one. */
public record ParsedPage(List<Listing> listings, Optional<URI> nextPage) {

    public ParsedPage {
        listings = List.copyOf(listings);
        Objects.requireNonNull(nextPage, "nextPage");
    }
}
