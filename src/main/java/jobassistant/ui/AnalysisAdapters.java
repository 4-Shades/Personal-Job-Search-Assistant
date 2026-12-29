package jobassistant.ui;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import jobassistant.app.port.RequirementReader;
import jobassistant.infra.llm.OllamaRequirementReader;

/**
 * What job analysis uses: the model, and an executor of its own. A model call can take minutes on a
 * slow computer, and must not hold up imports or discovery on the shared background thread (SRS-71).
 */
public record AnalysisAdapters(RequirementReader reader, Executor executor) {

    public AnalysisAdapters {
        Objects.requireNonNull(reader, "reader");
        Objects.requireNonNull(executor, "executor");
    }

    public static AnalysisAdapters production() {
        return new AnalysisAdapters(new OllamaRequirementReader(), Executors.newSingleThreadExecutor(work -> {
            Thread thread = new Thread(work, "job-analysis");
            thread.setDaemon(true);
            return thread;
        }));
    }
}
