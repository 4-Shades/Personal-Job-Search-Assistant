package jobassistant.domain.workflow;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Whether and how often a workflow runs by itself (SRS-20). */
public record Schedule(boolean enabled, Duration every) {

    public static final Duration SHORTEST = Duration.ofMinutes(5);
    public static final Duration LONGEST = Duration.ofDays(7);
    public static final String INTERVAL_MESSAGE = "The time between runs must be 5 minutes to 7 days";

    public Schedule {
        Objects.requireNonNull(every, "every");
        if (every.compareTo(SHORTEST) < 0 || every.compareTo(LONGEST) > 0) {
            throw new IllegalArgumentException(INTERVAL_MESSAGE);
        }
    }

    /** Off: nothing runs by itself until the user says so. */
    public static Schedule off() {
        return new Schedule(false, Duration.ofHours(6));
    }

    /**
     * Whether a run is due. It counts from the last run only, so any number of missed intervals give
     * one run (assumption A7). A last run in the future means that the computer's clock was wrong.
     */
    public boolean isDue(Optional<Instant> lastRun, Instant now) {
        return enabled && lastRun.map(last -> last.isAfter(now) || !now.isBefore(last.plus(every))).orElse(true);
    }

    /** When the next run is due; empty when switched off. A time that has passed means as soon as possible. */
    public Optional<Instant> next(Optional<Instant> lastRun, Instant now) {
        return !enabled ? Optional.empty()
                : Optional.of(isDue(lastRun, now) ? now : lastRun.orElseThrow().plus(every));
    }
}
