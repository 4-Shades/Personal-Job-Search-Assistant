package jobassistant.app.port;

/** Starting the application when the user logs in (SRS-61). These calls can take a moment. */
public interface LoginStart {

    boolean supported();

    boolean enabled();

    /** @throws LoginStartException if the operating system did not accept it */
    void enable(boolean on);

    /** The operating system refused the change. */
    class LoginStartException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public LoginStartException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
