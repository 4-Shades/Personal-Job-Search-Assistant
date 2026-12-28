package jobassistant.app.port;

import java.nio.file.Path;

/** SRS-80: a schema upgrade failed; the vault was put back and the backup is kept. */
public final class UpgradeFailedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient Path backup;

    public UpgradeFailedException(String message, Path backup) {
        super(message);
        this.backup = backup;
    }

    public Path backup() {
        return backup;
    }
}
