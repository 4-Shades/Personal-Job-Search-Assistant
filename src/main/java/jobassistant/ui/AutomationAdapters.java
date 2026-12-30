package jobassistant.ui;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * What scheduled work uses: the timer that looks for due runs, and a thread of its own, so that a
 * discovery run waiting between requests does not hold up an import (SRS-71). One thread, so that
 * runs follow each other.
 */
public record AutomationAdapters(Ticker ticker, Executor executor) {

    public AutomationAdapters {
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(executor, "executor");
    }

    public static AutomationAdapters production() {
        return new AutomationAdapters(Ticker.production(), Executors.newSingleThreadExecutor(work -> {
            Thread thread = new Thread(work, "workflow-runs");
            thread.setDaemon(true);
            return thread;
        }));
    }
}
