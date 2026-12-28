package jobassistant.testfixtures;

import java.util.function.Supplier;
import jobassistant.app.port.Transactions;

/** Runs the work directly. For use-case tests with in-memory repositories. */
public final class ImmediateTransactions implements Transactions {

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return work.get();
    }
}
