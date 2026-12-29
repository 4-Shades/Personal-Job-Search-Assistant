package jobassistant.testfixtures;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** A clock that starts at a fixed instant and moves on one minute each time it is read. */
public final class SteppingClock extends Clock {

    private final ZoneId zone;
    private Instant next;

    public SteppingClock(Instant start, ZoneId zone) {
        this.next = start;
        this.zone = zone;
    }

    @Override
    public synchronized Instant instant() {
        Instant now = next;
        next = next.plus(Duration.ofMinutes(1));
        return now;
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId newZone) {
        return new SteppingClock(next, newZone);
    }
}
