package jobassistant.wiring;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import jobassistant.app.port.EmbeddingModel;
import jobassistant.infra.index.BgeEmbeddingModel;

/**
 * What evidence matching uses: the embedding model, and an executor of its own, so that a job's
 * evidence appears at once even while discovery or an import runs (SRS-71).
 */
public record MatchingAdapters(EmbeddingModel model, Executor executor) {

    public MatchingAdapters {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(executor, "executor");
    }

    public static MatchingAdapters production() {
        return new MatchingAdapters(new BgeEmbeddingModel(), Executors.newSingleThreadExecutor(work -> {
            Thread thread = new Thread(work, "evidence-matching");
            thread.setDaemon(true);
            return thread;
        }));
    }
}
