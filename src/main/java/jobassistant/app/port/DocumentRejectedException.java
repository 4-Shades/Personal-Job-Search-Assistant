package jobassistant.app.port;

/** The file cannot be imported. The message says why, in words for the user. */
public final class DocumentRejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DocumentRejectedException(String message) {
        super(message);
    }

    public DocumentRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
