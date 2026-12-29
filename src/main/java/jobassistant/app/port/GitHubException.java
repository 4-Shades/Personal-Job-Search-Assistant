package jobassistant.app.port;

/** GitHub could not answer the request. The message is in words for the user. */
public final class GitHubException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public GitHubException(String message) {
        super(message);
    }

    public GitHubException(String message, Throwable cause) {
        super(message, cause);
    }
}
