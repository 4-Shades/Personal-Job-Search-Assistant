package jobassistant.domain.job;

/**
 * A listing as it arrives, pasted by the user (SRS-13) or fetched from a source (phase 13),
 * before {@link ListingNormalizer} turns it into a {@link Job}. Any value may be null or blank,
 * which means the listing does not state it.
 *
 * @param source      where it came from, such as "Manual" or a source's name
 * @param sourceJobId the source's own identifier for the listing, if it has one
 * @param url         the web address as typed or fetched
 * @param deadline    the application deadline as YYYY-MM-DD
 */
public record Listing(
        String source,
        String sourceJobId,
        String title,
        String company,
        String location,
        String url,
        String description,
        String deadline) {

    /** The source of a job the user pasted. */
    public static final String MANUAL_SOURCE = "Manual";

    /** A job the user pasted, with what they typed into the other fields. */
    public static Listing pasted(String url, String description, String title, String company, String location,
            String deadline) {
        return new Listing(MANUAL_SOURCE, null, title, company, location, url, description, deadline);
    }
}
