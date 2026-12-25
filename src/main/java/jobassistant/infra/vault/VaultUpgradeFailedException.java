package jobassistant.infra.vault;

import java.nio.file.Path;

/**
 * SRS-80: a schema migration failed. The vault was put back from the copy taken before the
 * migration, and that copy is kept at {@link #backup()}.
 */
public final class VaultUpgradeFailedException extends VaultException {

    private static final long serialVersionUID = 1L;

    private final transient Path backup;

    public VaultUpgradeFailedException(Path backup, Throwable cause) {
        super("The vault upgrade failed. The vault was put back as it was before the upgrade,"
                + " and a copy from before the upgrade is kept at " + backup, cause);
        this.backup = backup;
    }

    public Path backup() {
        return backup;
    }
}
