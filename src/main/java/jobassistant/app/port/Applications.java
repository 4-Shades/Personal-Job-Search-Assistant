package jobassistant.app.port;

import java.util.List;
import java.util.Optional;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.job.JobId;

/** The user's applications with exactly what each sends (SRS-45, SRS-50). Use inside {@link Transactions}. */
public interface Applications {

    /** Adds the application, or replaces the one with the same id. */
    void save(Application application);

    Optional<Application> find(PackageId id);

    /** Every application, the last prepared first. */
    List<Application> findAll();

    /**
     * Gives the applications of a job that is merged away to the job that is kept. The job is part
     * of what the user approves, so one that is not sent yet needs approval again.
     */
    void moveAll(JobId from, JobId to);
}
