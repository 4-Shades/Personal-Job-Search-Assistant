package jobassistant.app.port;

import java.time.Instant;
import java.util.Objects;

/** A headless run that did nothing, for the interface to report (SRS-63). It holds nothing personal. */
public record SkipNotice(Instant at, Reason reason) {

    public enum Reason {
        /** The vault was open in the interface or in another headless run. */
        ALREADY_OPEN,
        /** No passphrase was given, or it was wrong. */
        NOT_UNLOCKED
    }

    public SkipNotice {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(reason, "reason");
    }
}
