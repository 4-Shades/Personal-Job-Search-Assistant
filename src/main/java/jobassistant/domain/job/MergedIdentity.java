package jobassistant.domain.job;

import java.util.Objects;
import java.util.Optional;

/**
 * How a job merged away by the user (SRS-19) was identified, kept so that the same listing
 * fetched again counts as a duplicate of the job it was merged into (SRS-18).
 *
 * @param keptJob       the job it was merged into
 * @param normalizedUrl its URL in the form from {@link JobUrls#normalize}
 */
public record MergedIdentity(JobId keptJob, String source, Optional<String> sourceJobId,
        Optional<String> normalizedUrl) {

    public MergedIdentity {
        Objects.requireNonNull(keptJob, "keptJob");
        source = Text.required(source, "source", 200);
        sourceJobId = Text.optional(sourceJobId, "source job id", 500);
        normalizedUrl = Text.optional(normalizedUrl, "normalized URL", Job.MAX_URL_LENGTH);
    }

    /** The identity of a job that is merged into another. */
    public static MergedIdentity of(Job mergedAway, JobId keptJob) {
        return new MergedIdentity(keptJob, mergedAway.source(), mergedAway.sourceJobId(), mergedAway.normalizedUrl());
    }

    /** The same identity, now pointing to another kept job. */
    public MergedIdentity keptAs(JobId newKeptJob) {
        return new MergedIdentity(newKeptJob, source, sourceJobId, normalizedUrl);
    }
}
