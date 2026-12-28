package jobassistant.ui;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Runs work on the background executor and hands the result or failure to the JavaFX executor. */
public final class Async {

    private Async() {
    }

    public static <T> void run(Executor background, Executor fx, Supplier<T> work, Consumer<T> onSuccess,
            Consumer<RuntimeException> onFailure) {
        Objects.requireNonNull(work, "work");
        background.execute(() -> {
            T result;
            try {
                result = work.get();
            } catch (RuntimeException e) {
                fx.execute(() -> onFailure.accept(e));
                return;
            }
            fx.execute(() -> onSuccess.accept(result));
        });
    }
}
