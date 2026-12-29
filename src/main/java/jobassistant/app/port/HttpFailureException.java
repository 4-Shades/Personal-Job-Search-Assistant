package jobassistant.app.port;

/** The request got no reply: no network, refused, timed out. */
public final class HttpFailureException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public HttpFailureException(String message, Throwable cause) {
        super(message, cause);
    }
}
