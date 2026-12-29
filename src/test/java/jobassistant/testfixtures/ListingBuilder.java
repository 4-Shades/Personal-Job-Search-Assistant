package jobassistant.testfixtures;

import jobassistant.domain.job.Listing;

/**
 * {@code aListing().url("https://b.example/9").build()}. Defaults: a pasted "Java Developer" job at
 * "Acme Corp" in "Manila" with URL "https://a.example/1" and no deadline. Synthetic data only.
 */
public final class ListingBuilder {

    private String source = Listing.MANUAL_SOURCE;
    private String sourceJobId;
    private String title = "Java Developer";
    private String company = "Acme Corp";
    private String location = "Manila";
    private String url = "https://a.example/1";
    private String description = "Build REST APIs in Java.";
    private String deadline;

    private ListingBuilder() {
    }

    public static ListingBuilder aListing() {
        return new ListingBuilder();
    }

    public ListingBuilder source(String source, String sourceJobId) {
        this.source = source;
        this.sourceJobId = sourceJobId;
        return this;
    }

    public ListingBuilder title(String title) {
        this.title = title;
        return this;
    }

    public ListingBuilder company(String company) {
        this.company = company;
        return this;
    }

    public ListingBuilder location(String location) {
        this.location = location;
        return this;
    }

    public ListingBuilder url(String url) {
        this.url = url;
        return this;
    }

    public ListingBuilder description(String description) {
        this.description = description;
        return this;
    }

    public ListingBuilder deadline(String deadline) {
        this.deadline = deadline;
        return this;
    }

    public Listing build() {
        return new Listing(source, sourceJobId, title, company, location, url, description, deadline);
    }
}
