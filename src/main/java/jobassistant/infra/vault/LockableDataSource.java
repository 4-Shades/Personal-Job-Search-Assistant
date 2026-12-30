package jobassistant.infra.vault;

import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.logging.Logger;
import javax.sql.DataSource;

/**
 * Gives connections until the vault is locked, and none after. H2 opens the database again for any
 * new connection, so without this, work still running in the background would unlock the vault again.
 */
final class LockableDataSource implements DataSource {

    private final DataSource database;
    private boolean locked;

    LockableDataSource(DataSource database) {
        this.database = database;
    }

    /** No connection is being opened when this returns. */
    synchronized void lock() {
        locked = true;
    }

    @Override
    public synchronized Connection getConnection() throws SQLException {
        if (locked) {
            throw new SQLException("The vault is locked");
        }
        return database.getConnection();
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        throw new SQLFeatureNotSupportedException();
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException {
        return database.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
        database.setLogWriter(out);
    }

    @Override
    public void setLoginTimeout(int seconds) throws SQLException {
        database.setLoginTimeout(seconds);
    }

    @Override
    public int getLoginTimeout() throws SQLException {
        return database.getLoginTimeout();
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        return database.getParentLogger();
    }

    @Override
    public <T> T unwrap(Class<T> type) throws SQLException {
        throw new SQLException("Not a wrapper for " + type.getName());
    }

    @Override
    public boolean isWrapperFor(Class<?> type) {
        return false;
    }
}
