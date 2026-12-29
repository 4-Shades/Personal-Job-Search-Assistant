package jobassistant.app.jobs;

import java.util.List;
import java.util.Objects;
import jobassistant.domain.job.Job;

/** What happened to a listing offered to {@link JobIntake}. */
public sealed interface IntakeOutcome {

    /** A new job was stored, flagged if it may duplicate earlier jobs (SRS-19). */
    record Saved(Job job, List<Job> possibleDuplicateOf) implements IntakeOutcome {
        public Saved {
            Objects.requireNonNull(job, "job");
            possibleDuplicateOf = List.copyOf(possibleDuplicateOf);
        }
    }

    /** The listing is already stored as this job, so nothing was created (SRS-18). */
    record Duplicate(Job existing) implements IntakeOutcome {
        public Duplicate {
            Objects.requireNonNull(existing, "existing");
        }
    }

    /** The listing could not be used, for this reason. Nothing was stored. */
    record Rejected(String reason) implements IntakeOutcome {
        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
