package jobassistant.app.application;

/** There is no saved resume for the job, so there is nothing to apply with (SRS-45). */
public final class NoResumeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    NoResumeException() {
        super("There is no resume for this job yet. Generate one in the Documents tab first.");
    }
}
