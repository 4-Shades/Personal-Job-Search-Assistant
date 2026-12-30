package jobassistant.app.setup;

import java.nio.file.Path;
import java.util.Objects;
import jobassistant.app.port.VaultSession;

/** The outcome of an unlock attempt. */
public sealed interface UnlockResult {

    record Unlocked(VaultSession session) implements UnlockResult {

        public Unlocked {
            Objects.requireNonNull(session, "session");
        }
    }

    /** SRS-58: refused; nothing was opened or changed. */
    record WrongPassphrase() implements UnlockResult {
    }

    /** SRS-63: another window or a scheduled run has the vault open; nothing was changed. */
    record InUse() implements UnlockResult {
    }

    /** SRS-80: the upgrade failed, the vault was put back, and the backup is kept here. */
    record UpgradeFailed(String message, Path backup) implements UnlockResult {
    }

    /** No vault is known, so setup must run first. */
    record NeedsSetup() implements UnlockResult {
    }
}
