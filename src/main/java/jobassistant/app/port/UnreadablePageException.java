package jobassistant.app.port;

/** A fetched page is not in the form its source publishes. The message is shown to the user. */
public final class UnreadablePageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UnreadablePageException(String message) {
        super(message);
    }

    public UnreadablePageException(String message, Throwable cause) {
        super(message, cause);
    }
}
