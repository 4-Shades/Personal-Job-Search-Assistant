package jobassistant.app.discovery;

import java.util.Objects;

/**
 * One line of the run log: what happened to a source, and what its listings became.
 *
 * @param saved        new jobs stored
 * @param alreadySaved listings that were duplicates of stored jobs (SRS-18)
 * @param flagged      new jobs flagged as possible duplicates (SRS-19), counted in {@code saved} too
 * @param rejected     listings that could not be used, such as one with no description
 */
public record SourceReport(String source, SourceOutcome outcome, String message, int saved, int alreadySaved,
        int flagged, int rejected) {

    public SourceReport {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(message, "message");
    }
}
