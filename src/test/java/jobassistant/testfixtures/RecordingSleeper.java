package jobassistant.testfixtures;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import jobassistant.app.port.Sleeper;

/** Records each wait and moves the {@link MutableClock} on by it, so tests take no real time. */
public final class RecordingSleeper implements Sleeper {

    private final MutableClock clock;
    private final List<Duration> sleeps = new ArrayList<>();

    public RecordingSleeper(MutableClock clock) {
        this.clock = clock;
    }

    @Override
    public synchronized void sleep(Duration duration) {
        sleeps.add(duration);
        clock.advance(duration);
    }

    public synchronized List<Duration> sleeps() {
        return List.copyOf(sleeps);
    }
}
