package jobassistant.app.port;

import java.time.Duration;

/** Waits, so discovery can keep to a source's rate limit (SRS-83); tests wait on a fake clock instead. */
@FunctionalInterface
public interface Sleeper {

    void sleep(Duration duration);

    /** Waits on the current thread. An interrupt stops the wait and is kept for the caller. */
    static Sleeper threadSleep() {
        return duration -> {
            try {
                Thread.sleep(duration);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Discovery was stopped while waiting", e);
            }
        };
    }
}
