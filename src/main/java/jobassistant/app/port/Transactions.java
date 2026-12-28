package jobassistant.app.port;

import java.util.function.Supplier;

/**
 * Runs a use case's work in one transaction, so a record and its links are saved together or
 * not at all (SRS-89). A call inside another joins it. If any part fails, all of it is undone.
 */
public interface Transactions {

    <T> T inTransaction(Supplier<T> work);

    default void run(Runnable work) {
        inTransaction(() -> {
            work.run();
            return null;
        });
    }
}
