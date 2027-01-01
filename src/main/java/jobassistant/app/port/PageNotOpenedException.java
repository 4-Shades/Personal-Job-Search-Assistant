package jobassistant.app.port;

/** The browser could not be started. The message is for the user. */
public final class PageNotOpenedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PageNotOpenedException(String message, Throwable cause) {
        super(message, cause);
    }
}
