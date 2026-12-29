package jobassistant.app.port;

/**
 * The language model could not be asked: Ollama is not running, the model is not installed, or no
 * answer came in time (SRS-3). The message is written for the user.
 */
public class LlmUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LlmUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
