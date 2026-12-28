package jobassistant.domain.job;

/**
 * A job's work arrangement (SRS-21). {@link #NOT_STATED} records that the description does not
 * say (SRS-22).
 */
public enum WorkArrangement {
    ONSITE,
    HYBRID,
    REMOTE,
    NOT_STATED
}
