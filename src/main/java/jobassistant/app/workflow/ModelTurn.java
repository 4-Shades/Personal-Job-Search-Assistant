package jobassistant.app.workflow;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Gives a run the language model for one job at a time. The model's executor is shared with what the
 * user starts, so a long scheduled run delays the user by one job at most (SRS-71).
 */
public final class ModelTurn {

    private final Executor model;

    public ModelTurn(Executor model) {
        this.model = model;
    }

    <T> T take(Supplier<T> work) {
        try {
            return CompletableFuture.supplyAsync(work, model).join();
        } catch (CompletionException e) {
            throw e.getCause() instanceof RuntimeException cause ? cause : e;
        }
    }
}
