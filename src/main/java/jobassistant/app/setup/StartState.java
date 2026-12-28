package jobassistant.app.setup;

import java.nio.file.Path;
import java.util.Objects;

/** What the application shows first. */
public sealed interface StartState {

    /** No vault is known. The notice, if not null, says why a remembered folder was not used. */
    record NeedsSetup(String notice) implements StartState {
    }

    /** A vault is known and needs the passphrase (SRS-58). */
    record NeedsUnlock(Path dataFolder) implements StartState {

        public NeedsUnlock {
            Objects.requireNonNull(dataFolder, "dataFolder");
        }
    }
}
