package jobassistant.ui;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Calls something again and again until it is stopped. Tests call it by hand instead of waiting. */
@FunctionalInterface
public interface Ticker {

    /** @return stops the ticking */
    Runnable start(Duration period, Runnable task);

    static Ticker production() {
        return (period, task) -> {
            ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(work -> {
                Thread thread = new Thread(work, "schedule-timer");
                thread.setDaemon(true);
                return thread;
            });
            timer.scheduleWithFixedDelay(task, period.toMillis(), period.toMillis(), TimeUnit.MILLISECONDS);
            return timer::shutdownNow;
        };
    }
}
