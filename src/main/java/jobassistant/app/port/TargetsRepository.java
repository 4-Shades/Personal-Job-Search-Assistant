package jobassistant.app.port;

import jobassistant.domain.profile.JobTargets;

/** The stored job targets (SRS-30). Use inside {@link Transactions}. */
public interface TargetsRepository {

    /** The stored targets, or {@link JobTargets#none()}. */
    JobTargets load();

    /** Replaces the stored targets. */
    void save(JobTargets targets);
}
