package jobassistant.app.port;

import java.util.List;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.SubmissionAttempt;

/** Keeps every submission attempt. A recorded attempt must survive a crash. */
public interface SubmissionLog {

    void record(SubmissionAttempt attempt);

    /** The package's attempts, oldest first. */
    List<SubmissionAttempt> of(PackageId application);
}
