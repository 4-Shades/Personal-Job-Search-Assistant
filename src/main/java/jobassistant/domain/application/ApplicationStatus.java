package jobassistant.domain.application;

/** Where an application stands before and when it is sent (SRS-50, SRS-52). */
public enum ApplicationStatus {
    /** Not approved as it is now. */
    PREPARING,
    /** Approved as it is now, and not sent. */
    READY,
    APPLIED
}
