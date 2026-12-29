package jobassistant.domain.application;

/** A package was about to be used without the user's approval of exactly this content (SRS-46). */
public final class NotApprovedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    NotApprovedException() {
        super("This application is not approved as it is now. Review and approve it first.");
    }
}
