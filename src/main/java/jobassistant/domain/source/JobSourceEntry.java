package jobassistant.domain.source;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;

/**
 * A job source in the list (SRS-14): where it is, whether the user found that its terms permit
 * automated access, and the least time between two requests to it (SRS-83). Only a permitted
 * source is ever fetched (SRS-15).
 */
public record JobSourceEntry(SourceId id, String name, SourceKind kind, URI url, boolean permitted,
        Duration minInterval) {

    public static final Duration MIN_INTERVAL = Duration.ofSeconds(1);
    public static final Duration MAX_INTERVAL = Duration.ofHours(1);
    public static final String INTERVAL_MESSAGE = "The time between requests must be 1 to 3600 seconds";
    /** The source name of pasted jobs, which no source may take. */
    static final String MANUAL = "Manual";

    public JobSourceEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        name = name.strip().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw new IllegalArgumentException("The source name must not be blank");
        }
        if (name.length() > 200) {
            throw new IllegalArgumentException("The source name must not be longer than 200 characters");
        }
        if (name.equalsIgnoreCase(MANUAL)) {
            throw new IllegalArgumentException("\"Manual\" is the source of pasted jobs. Choose another name");
        }
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(url, "url");
        String scheme = url.getScheme() == null ? "" : url.getScheme().toLowerCase(Locale.ROOT);
        if (!(scheme.equals("http") || scheme.equals("https")) || url.getHost() == null
                || url.toString().length() > 2000) {
            throw new IllegalArgumentException("Enter the source's web address, starting with http:// or https://");
        }
        Objects.requireNonNull(minInterval, "minInterval");
        if (minInterval.compareTo(MIN_INTERVAL) < 0 || minInterval.compareTo(MAX_INTERVAL) > 0) {
            throw new IllegalArgumentException(INTERVAL_MESSAGE);
        }
    }

    public JobSourceEntry withPermitted(boolean newPermitted) {
        return new JobSourceEntry(id, name, kind, url, newPermitted, minInterval);
    }
}
