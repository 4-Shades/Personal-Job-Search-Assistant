package jobassistant.domain.match;

/** The five factors of the match score (SRS 2.2.4), in display order. */
public enum Factor {
    SKILLS("S", "Skills"),
    TECHNOLOGY("T", "Technology"),
    /** Experience, education or certification. */
    EXPERIENCE("E", "Experience"),
    PROJECTS("P", "Projects"),
    CAREER("C", "Career alignment");

    private final String code;
    private final String label;

    Factor(String code, String label) {
        this.code = code;
        this.label = label;
    }

    /** The one-letter code used in the formula, such as {@code S}. */
    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    /** For messages, such as {@code Skills (S)}. */
    public String displayName() {
        return label + " (" + code + ")";
    }
}
