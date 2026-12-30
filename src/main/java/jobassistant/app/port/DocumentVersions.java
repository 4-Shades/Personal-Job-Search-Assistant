package jobassistant.app.port;

import java.util.List;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.job.JobId;

/**
 * Saved versions of generated documents (SRS-44). There is no way to change or replace one. Use
 * inside {@link Transactions}.
 */
public interface DocumentVersions {

    /** Adds the version; fails if the job already has that number for that kind of document. */
    void add(DocumentVersion version);

    /** Every version for the job, oldest first. */
    List<DocumentVersion> findByJob(JobId job);

    /**
     * Gives the versions of a job that is merged away to the job that is kept. Their numbers follow
     * the kept job's; ids and content stay.
     */
    void moveAll(JobId from, JobId to);
}
