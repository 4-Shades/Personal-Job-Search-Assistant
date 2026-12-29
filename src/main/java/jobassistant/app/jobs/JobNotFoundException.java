package jobassistant.app.jobs;

/** The job was deleted or merged away since it was shown. */
public final class JobNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public JobNotFoundException() {
        super("That job no longer exists");
    }
}
