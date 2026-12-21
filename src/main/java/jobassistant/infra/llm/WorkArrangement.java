package jobassistant.infra.llm;

/**
 * Work arrangement as extracted from a job description (SRS-21). {@link #NOT_STATED}
 * records that the description does not say (SRS-22).
 */
public enum WorkArrangement {
    ONSITE,
    HYBRID,
    REMOTE,
    NOT_STATED
}
