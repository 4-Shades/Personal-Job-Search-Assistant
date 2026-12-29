package jobassistant.domain.application;

import java.time.Instant;
import java.util.Objects;

/** One step in sending a package, kept so that nothing is sent twice (SRS-65). */
public record SubmissionAttempt(PackageId application, PackageHash hash, Instant at, State state) {

    /** How far it got. */
    public enum State {
        /** Not approved, so nothing was sent. */
        REFUSED,
        /** Recorded before sending. If nothing follows, the outcome is unknown. */
        STARTED,
        SENT,
        /** The receiver certainly did not get it. */
        NOT_SENT,
        UNKNOWN
    }

    public SubmissionAttempt {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(hash, "hash");
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(state, "state");
    }
}
