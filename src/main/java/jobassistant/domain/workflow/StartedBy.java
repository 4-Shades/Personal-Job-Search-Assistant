package jobassistant.domain.workflow;

/** What started a run. */
public enum StartedBy {
    USER,
    SCHEDULE,
    /** The user retried a failed run. */
    RETRY
}
