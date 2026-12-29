package jobassistant.domain.job;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Turns a {@link Listing} into a {@link Job} with the SRS-17 fields. Blank values are recorded as
 * not stated (SRS-22). One-line fields lose control characters and extra whitespace; the
 * description keeps its line breaks. A value that cannot be used is refused with a message
 * the user can act on.
 */
public final class ListingNormalizer {

    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}&&[^\\n\\t]]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern BLANK_LINE_RUN = Pattern.compile("\\n{3,}");
    private static final String URL_MESSAGE = "Enter the job's web address, starting with http:// or https://";

    /** @param foundAt the date found (SRS-17): when the listing was pasted or fetched */
    public Job normalize(Listing listing, Instant foundAt) {
        Objects.requireNonNull(listing, "listing");
        Objects.requireNonNull(foundAt, "foundAt");
        String description = description(listing.description());
        if (description.isEmpty()) {
            throw new IllegalArgumentException("Paste the job description");
        }
        String source = oneLine(listing.source());
        return Job.builder()
                .source(source.isEmpty() ? Listing.MANUAL_SOURCE : source)
                .sourceJobId(stated(listing.sourceJobId()))
                .title(stated(listing.title()))
                .company(stated(listing.company()))
                .location(stated(listing.location()))
                .url(url(listing.url()))
                .description(description)
                .deadline(deadline(listing.deadline()))
                .discoveredAt(foundAt)
                .build();
    }

    private static String stated(String value) {
        String cleaned = oneLine(value);
        return cleaned.isEmpty() ? null : cleaned;
    }

    private static String oneLine(String value) {
        if (value == null) {
            return "";
        }
        return WHITESPACE.matcher(CONTROL.matcher(value).replaceAll(" ")).replaceAll(" ").strip();
    }

    private static String description(String value) {
        if (value == null) {
            return "";
        }
        String unixLines = value.replace("\r\n", "\n").replace('\r', '\n');
        return BLANK_LINE_RUN.matcher(CONTROL.matcher(unixLines).replaceAll("")).replaceAll("\n\n").strip();
    }

    private static URI url(String value) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty()) {
            return null;
        }
        if (text.length() > Job.MAX_URL_LENGTH) {
            throw new IllegalArgumentException("The URL must not be longer than " + Job.MAX_URL_LENGTH + " characters");
        }
        URI uri;
        try {
            uri = new URI(text);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException(URL_MESSAGE, e);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null || uri.getHost().isEmpty()) {
            throw new IllegalArgumentException(URL_MESSAGE);
        }
        return uri;
    }

    private static LocalDate deadline(String value) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Enter the deadline as YYYY-MM-DD, for example 2027-01-31", e);
        }
    }
}
