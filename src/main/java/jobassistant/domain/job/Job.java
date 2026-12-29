package jobassistant.domain.job;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * A stored job: the normalized listing fields of SRS-17, what extraction found (SRS-21) and
 * its requirements. An empty value means the job does not state it (SRS-22). A pasted job may
 * state only its description. {@link ListingNormalizer} builds jobs from listings and
 * {@link JobDeduplicator} decides which are duplicates.
 */
public record Job(
        JobId id,
        String source,
        Optional<String> sourceJobId,
        Optional<String> title,
        Optional<String> company,
        Optional<String> location,
        Optional<URI> url,
        String description,
        WorkArrangement arrangement,
        OptionalInt minimumYears,
        Optional<LocalDate> deadline,
        Optional<LocalDate> postedOn,
        Instant discoveredAt,
        AnalysisState analysisState,
        List<JobRequirement> requirements) {

    public static final int MAX_YEARS = 40;
    public static final int MAX_URL_LENGTH = 2000;

    public Job {
        Objects.requireNonNull(id, "id");
        source = Text.required(source, "source", 200);
        sourceJobId = Text.optional(sourceJobId, "source job id", 500);
        title = Text.optional(title, "title", 300);
        company = Text.optional(company, "company", 300);
        location = Text.optional(location, "location", 300);
        Objects.requireNonNull(url, "url");
        url.ifPresent(address -> {
            if (address.toString().length() > MAX_URL_LENGTH) {
                throw new IllegalArgumentException("The URL must not be longer than " + MAX_URL_LENGTH + " characters");
            }
        });
        description = Text.required(description, "description", Integer.MAX_VALUE);
        Objects.requireNonNull(arrangement, "arrangement");
        Objects.requireNonNull(minimumYears, "minimumYears");
        minimumYears.ifPresent(Job::requireYearsInRange);
        Objects.requireNonNull(deadline, "deadline");
        Objects.requireNonNull(postedOn, "postedOn");
        Objects.requireNonNull(discoveredAt, "discoveredAt");
        Objects.requireNonNull(analysisState, "analysisState");
        requirements = List.copyOf(requirements);
        Set<JobRequirement> seen = new HashSet<>();
        for (JobRequirement requirement : requirements) {
            if (!seen.add(requirement)) {
                throw new IllegalArgumentException("The requirement \"" + requirement.text() + "\" is listed twice");
            }
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    /** The same job with new requirements, after analysis or a correction by the user (SRS-24). */
    public Job withRequirements(List<JobRequirement> newRequirements, AnalysisState state) {
        return new Job(id, source, sourceJobId, title, company, location, url, description, arrangement,
                minimumYears, deadline, postedOn, discoveredAt, state, newRequirements);
    }

    /** The same job with what it states besides requirements corrected by the user (SRS-24). */
    public Job withStated(WorkArrangement newArrangement, OptionalInt years, Optional<LocalDate> newDeadline,
            AnalysisState state) {
        return new Job(id, source, sourceJobId, title, company, location, url, description, newArrangement, years,
                newDeadline, postedOn, discoveredAt, state, requirements);
    }

    /**
     * The job with what extraction read from its description (SRS-21). A deadline already stated by
     * the user or the source is kept, because it is more reliable than the model's reading.
     */
    public Job analyzed(JobAnalysis analysis) {
        Objects.requireNonNull(analysis, "analysis");
        return new Job(id, source, sourceJobId, title, company, location, url, description, analysis.arrangement(),
                analysis.minimumYears(), deadline.or(analysis::deadline), postedOn, discoveredAt,
                AnalysisState.ANALYZED, analysis.requirements());
    }

    static void requireYearsInRange(int years) {
        if (years < 0 || years > MAX_YEARS) {
            throw new IllegalArgumentException(
                    "The minimum years of experience must be 0 to " + MAX_YEARS + ", was " + years);
        }
    }

    /** The URL in the form used to compare jobs (SRS-18, assumption A4); not stated without a URL. */
    public Optional<String> normalizedUrl() {
        return url.map(JobUrls::normalize);
    }

    /**
     * This job, with each value it does not state taken from the other job: what "Merge" keeps
     * (SRS-19). Identity, source, description, date found and requirements stay this job's.
     */
    public Job filledFrom(Job other) {
        Objects.requireNonNull(other, "other");
        return new Job(id, source, sourceJobId, title.or(other::title), company.or(other::company),
                location.or(other::location), url.or(other::url), description,
                arrangement == WorkArrangement.NOT_STATED ? other.arrangement : arrangement,
                minimumYears.isPresent() ? minimumYears : other.minimumYears,
                deadline.or(other::deadline), postedOn.or(other::postedOn), discoveredAt, analysisState, requirements);
    }

    /** Builds a job. Anything not set is not stated; the id is random unless set. */
    public static final class Builder {

        private JobId id = JobId.random();
        private String source;
        private Optional<String> sourceJobId = Optional.empty();
        private Optional<String> title = Optional.empty();
        private Optional<String> company = Optional.empty();
        private Optional<String> location = Optional.empty();
        private Optional<URI> url = Optional.empty();
        private String description;
        private WorkArrangement arrangement = WorkArrangement.NOT_STATED;
        private OptionalInt minimumYears = OptionalInt.empty();
        private Optional<LocalDate> deadline = Optional.empty();
        private Optional<LocalDate> postedOn = Optional.empty();
        private Instant discoveredAt;
        private AnalysisState analysisState = AnalysisState.NOT_ANALYZED;
        private List<JobRequirement> requirements = List.of();

        private Builder() {
        }

        public Builder id(JobId id) {
            this.id = id;
            return this;
        }

        public Builder source(String source) {
            this.source = source;
            return this;
        }

        public Builder sourceJobId(String sourceJobId) {
            this.sourceJobId = Optional.ofNullable(sourceJobId);
            return this;
        }

        public Builder title(String title) {
            this.title = Optional.ofNullable(title);
            return this;
        }

        public Builder company(String company) {
            this.company = Optional.ofNullable(company);
            return this;
        }

        public Builder location(String location) {
            this.location = Optional.ofNullable(location);
            return this;
        }

        public Builder url(URI url) {
            this.url = Optional.ofNullable(url);
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder arrangement(WorkArrangement arrangement) {
            this.arrangement = arrangement;
            return this;
        }

        public Builder minimumYears(int years) {
            this.minimumYears = OptionalInt.of(years);
            return this;
        }

        public Builder minimumYears(OptionalInt years) {
            this.minimumYears = years;
            return this;
        }

        public Builder deadline(LocalDate deadline) {
            this.deadline = Optional.ofNullable(deadline);
            return this;
        }

        public Builder postedOn(LocalDate postedOn) {
            this.postedOn = Optional.ofNullable(postedOn);
            return this;
        }

        public Builder discoveredAt(Instant discoveredAt) {
            this.discoveredAt = discoveredAt;
            return this;
        }

        public Builder analysisState(AnalysisState analysisState) {
            this.analysisState = analysisState;
            return this;
        }

        public Builder requirements(List<JobRequirement> requirements) {
            this.requirements = requirements;
            return this;
        }

        public Job build() {
            return new Job(id, source, sourceJobId, title, company, location, url, description, arrangement,
                    minimumYears, deadline, postedOn, discoveredAt, analysisState, requirements);
        }
    }
}
