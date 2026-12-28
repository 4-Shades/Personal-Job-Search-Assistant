package jobassistant.testfixtures;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.WorkArrangement;

/**
 * {@code aJob().title("Backend Developer").build()}. Defaults: a pasted "Software Engineer" job
 * at "Example Co" found at 2026-12-20T08:00Z, with nothing optional stated.
 */
public final class JobBuilder {

    private final Job.Builder builder = Job.builder()
            .source("Pasted")
            .title("Software Engineer")
            .company("Example Co")
            .description("Write and test software.")
            .discoveredAt(Instant.parse("2026-12-20T08:00:00Z"));

    private JobBuilder() {
    }

    public static JobBuilder aJob() {
        return new JobBuilder();
    }

    public JobBuilder title(String title) {
        builder.title(title);
        return this;
    }

    public JobBuilder company(String company) {
        builder.company(company);
        return this;
    }

    public JobBuilder location(String location) {
        builder.location(location);
        return this;
    }

    public JobBuilder url(String url) {
        builder.url(URI.create(url));
        return this;
    }

    public JobBuilder source(String source, String sourceJobId) {
        builder.source(source).sourceJobId(sourceJobId);
        return this;
    }

    public JobBuilder description(String description) {
        builder.description(description);
        return this;
    }

    public JobBuilder arrangement(WorkArrangement arrangement) {
        builder.arrangement(arrangement);
        return this;
    }

    public JobBuilder minimumYears(int years) {
        builder.minimumYears(years);
        return this;
    }

    public JobBuilder deadline(LocalDate deadline) {
        builder.deadline(deadline);
        return this;
    }

    public JobBuilder postedOn(LocalDate postedOn) {
        builder.postedOn(postedOn);
        return this;
    }

    public JobBuilder discoveredAt(Instant discoveredAt) {
        builder.discoveredAt(discoveredAt);
        return this;
    }

    public JobBuilder requirements(List<JobRequirement> requirements) {
        builder.requirements(requirements);
        return this;
    }

    public Job build() {
        return builder.build();
    }
}
