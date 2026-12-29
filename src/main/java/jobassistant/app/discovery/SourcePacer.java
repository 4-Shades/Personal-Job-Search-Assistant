package jobassistant.app.discovery;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.port.Sleeper;
import jobassistant.domain.source.SourceId;

/**
 * Keeps each source's pace across runs while the application is open (SRS-83): the least time
 * between two requests, and any pause a site asked for.
 */
final class SourcePacer {

    private final Clock clock;
    private final Sleeper sleeper;
    private final Map<SourceId, Instant> lastRequest = new HashMap<>();
    private final Map<SourceId, Instant> pausedUntil = new HashMap<>();

    SourcePacer(Clock clock, Sleeper sleeper) {
        this.clock = clock;
        this.sleeper = sleeper;
    }

    /** Waits until a request to this source keeps to its interval, then counts the request as made. */
    void awaitTurn(SourceId source, Duration minInterval) {
        Instant last = lastRequest.get(source);
        if (last != null) {
            Duration wait = Duration.between(clock.instant(), last.plus(minInterval));
            if (wait.isPositive()) {
                sleeper.sleep(wait);
            }
        }
        lastRequest.put(source, clock.instant());
    }

    void pause(SourceId source, Instant until) {
        pausedUntil.merge(source, until, (old, next) -> next.isAfter(old) ? next : old);
    }

    /** When the pause ends, if the source is still paused. */
    Optional<Instant> pausedUntil(SourceId source) {
        Instant until = pausedUntil.get(source);
        return until != null && until.isAfter(clock.instant()) ? Optional.of(until) : Optional.empty();
    }
}
