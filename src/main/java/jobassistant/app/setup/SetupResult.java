package jobassistant.app.setup;

import java.util.Objects;
import jobassistant.app.port.VaultSession;

/** The outcome of setup. */
public sealed interface SetupResult {

    /** The vault was created and is unlocked. */
    record Completed(VaultSession session) implements SetupResult {

        public Completed {
            Objects.requireNonNull(session, "session");
        }
    }

    /** Nothing was created; the reason is written for the user. */
    record Refused(String reason) implements SetupResult {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
