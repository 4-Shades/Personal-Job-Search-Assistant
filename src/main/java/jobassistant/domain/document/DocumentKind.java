package jobassistant.domain.document;

/** What a generated document is. */
public enum DocumentKind {
    RESUME("Resume"),
    COVER_LETTER("Cover letter");

    private final String label;

    DocumentKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
