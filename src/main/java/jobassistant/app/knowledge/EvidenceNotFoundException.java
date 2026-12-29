package jobassistant.app.knowledge;

/** The item was deleted, or never existed. */
public final class EvidenceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public EvidenceNotFoundException() {
        super("This evidence item no longer exists");
    }
}
