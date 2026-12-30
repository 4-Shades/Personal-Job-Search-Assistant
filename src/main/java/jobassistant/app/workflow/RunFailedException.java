package jobassistant.app.workflow;

/** The work the user started ended with an unexpected error, which is in the run log. */
public final class RunFailedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    RunFailedException(String message) {
        super(message);
    }
}
