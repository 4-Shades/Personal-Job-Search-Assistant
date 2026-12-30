package jobassistant.ui;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import jobassistant.app.port.SkipNotices;
import jobassistant.infra.vault.FileSkipNotices;

/**
 * What scheduled work uses: the timer that looks for due runs, and a thread of its own, so that a
 * discovery run waiting between requests does not hold up an import (SRS-71). One thread, so that
 * runs follow each other.
 *
 * @param notices what headless runs left to say that they were skipped (SRS-63)
 */
public record AutomationAdapters(Ticker ticker, Executor executor, SkipNotices notices) {

    public AutomationAdapters {
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(executor, "executor");
        Objects.requireNonNull(notices, "notices");
    }

    public static AutomationAdapters production() {
        return new AutomationAdapters(Ticker.production(), Executors.newSingleThreadExecutor(work -> {
            Thread thread = new Thread(work, "workflow-runs");
            thread.setDaemon(true);
            return thread;
        }), new FileSkipNotices());
    }
}
