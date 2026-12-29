package jobassistant.infra.persistence;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import jobassistant.app.port.CredentialStore;

/** Credentials in the vault's {@code credential} table, encrypted with the rest of the file (SRS-85). */
public final class JdbcCredentialStore implements CredentialStore {

    private final JdbcTransactions transactions;
    private final Clock clock;

    public JdbcCredentialStore(JdbcTransactions transactions, Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Optional<String> get(String name) {
        Objects.requireNonNull(name, "name");
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT secret FROM credential WHERE name = ?")) {
                select.setString(1, name);
                try (ResultSet row = select.executeQuery()) {
                    return row.next() ? Optional.of(row.getString(1)) : Optional.<String>empty();
                }
            }
        });
    }

    @Override
    public void save(String name, String secret) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(secret, "secret");
        Jdbc.run(() -> {
            try (PreparedStatement merge = transactions.connection().prepareStatement(
                    "MERGE INTO credential (name, secret, updated_at) KEY (name) VALUES (?, ?, ?)")) {
                merge.setString(1, name);
                merge.setString(2, secret);
                merge.setObject(3, Jdbc.utc(clock.instant()));
                merge.executeUpdate();
            }
        });
    }

    @Override
    public void delete(String name) {
        Objects.requireNonNull(name, "name");
        Jdbc.run(() -> {
            try (PreparedStatement delete = transactions.connection().prepareStatement(
                    "DELETE FROM credential WHERE name = ?")) {
                delete.setString(1, name);
                delete.executeUpdate();
            }
        });
    }
}
