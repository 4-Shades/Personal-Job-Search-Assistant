package jobassistant.app.application;

import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.ApplicationStatus;
import jobassistant.domain.application.Approval;
import jobassistant.domain.job.Job;

/**
 * An application with its job, as the user sees it.
 *
 * @param approval the approval of the content as it is now, if there is one
 */
public record ApplicationEntry(Application application, Job job, Optional<Approval> approval) {

    public ApplicationEntry {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(job, "job");
        Objects.requireNonNull(approval, "approval");
    }

    public ApplicationStatus status() {
        return application.status(approval);
    }
}
