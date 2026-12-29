package jobassistant.domain.job;

import java.util.Objects;

/** A listing that is already stored (SRS-18), so no job is created for it. */
public record Duplicate(JobId existing, Reason reason) {

    public enum Reason {
        /** The same source and the same source identifier. */
        SAME_SOURCE_ID,
        /** The same URL, compared as in {@link JobUrls}. */
        SAME_URL
    }

    public Duplicate {
        Objects.requireNonNull(existing, "existing");
        Objects.requireNonNull(reason, "reason");
    }
}
