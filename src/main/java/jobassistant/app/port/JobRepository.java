package jobassistant.app.port;

import java.util.List;
import java.util.Optional;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;

/** Stored jobs with their requirements (SRS-17, SRS-21). Use inside {@link Transactions}. */
public interface JobRepository {

    /** Adds the job, or replaces the stored job with the same id, requirements included. */
    void save(Job job);

    Optional<Job> findById(JobId id);

    List<Job> findAll();

    /** Deletes the job and its requirements. */
    void delete(JobId id);
}
