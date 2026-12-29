package jobassistant.domain.job;

/**
 * A job's work arrangement (SRS-21). {@link #NOT_STATED} records that the description does not
 * say (SRS-22).
 */
public enum WorkArrangement {
    ONSITE("On-site"),
    HYBRID("Hybrid"),
    REMOTE("Remote"),
    NOT_STATED("Not stated");

    private final String label;

    WorkArrangement(String label) {
        this.label = label;
    }

    /** For display, such as {@code On-site}. */
    public String label() {
        return label;
    }
}
