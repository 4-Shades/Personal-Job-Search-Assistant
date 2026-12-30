package jobassistant.app.port;

/** An email was not sent. The message is for the user. */
public class MailFailedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public MailFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
