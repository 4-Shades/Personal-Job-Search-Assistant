package jobassistant.infra.persistence;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Supplier;
import javax.sql.DataSource;
import jobassistant.app.port.Transactions;

/**
 * One JDBC transaction per call, bound to the calling thread. A call inside another joins it.
 * If a joined call fails, the whole transaction is rolled back even if the outer work catches
 * the failure, so a record is never saved without its links (SRS-89).
 */
public final class JdbcTransactions implements Transactions {

    private final DataSource dataSource;
    private final ThreadLocal<Active> active = new ThreadLocal<>();

    public JdbcTransactions(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        Objects.requireNonNull(work, "work");
        Active current = active.get();
        if (current != null) {
            try {
                return work.get();
            } catch (RuntimeException | Error e) {
                current.rollbackOnly = true;
                throw e;
            }
        }

        Connection connection = Jdbc.call(() -> {
            Connection opened = dataSource.getConnection();
            opened.setAutoCommit(false);
            return opened;
        });
        Active transaction = new Active(connection);
        active.set(transaction);
        try {
            T result = work.get();
            if (transaction.rollbackOnly) {
                throw new PersistenceException("The transaction was rolled back because part of it failed");
            }
            Jdbc.run(connection::commit);
            return result;
        } catch (RuntimeException | Error e) {
            try {
                connection.rollback();
            } catch (SQLException rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            throw e;
        } finally {
            active.remove();
            Jdbc.run(connection::close);
        }
    }

    /** The connection of the current transaction, for the repositories. */
    Connection connection() {
        Active current = active.get();
        if (current == null) {
            throw new IllegalStateException("Repositories must be used inside Transactions.inTransaction");
        }
        return current.connection;
    }

    private static final class Active {

        private final Connection connection;
        private boolean rollbackOnly;

        private Active(Connection connection) {
            this.connection = connection;
        }
    }
}
