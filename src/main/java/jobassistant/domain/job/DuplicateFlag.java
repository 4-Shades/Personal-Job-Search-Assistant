package jobassistant.domain.job;

import java.util.Objects;

/** {@code job} may be a duplicate of the earlier {@code of}, for the user to review (SRS-19). */
public record DuplicateFlag(Job job, Job of) {

    public DuplicateFlag {
        Objects.requireNonNull(job, "job");
        Objects.requireNonNull(of, "of");
    }

    public JobPair pair() {
        return JobPair.of(job.id(), of.id());
    }
}
