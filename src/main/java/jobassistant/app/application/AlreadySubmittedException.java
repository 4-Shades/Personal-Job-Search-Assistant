package jobassistant.app.application;

/** The application was sent, or may have been, so it is not sent again (SRS-65). */
public final class AlreadySubmittedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    AlreadySubmittedException(boolean certain) {
        super(certain ? "This application was already submitted."
                : "This application may have been submitted already. Check with the employer or portal first.");
    }
}
