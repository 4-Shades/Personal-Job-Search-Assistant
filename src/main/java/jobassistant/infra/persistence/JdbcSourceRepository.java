package jobassistant.infra.persistence;

import java.net.URI;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jobassistant.app.port.SourceRepository;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;
import jobassistant.domain.source.SourceKind;

/** The source list in {@code job_source} (migration V7). Names are unique without regard to case. */
public final class JdbcSourceRepository implements SourceRepository {

    private static final String COLUMNS = "id, name, kind, url, permitted, min_interval_seconds";

    private final JdbcTransactions transactions;

    public JdbcSourceRepository(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public List<JobSourceEntry> findAll() {
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT " + COLUMNS + " FROM job_source ORDER BY sort_order, name_key")) {
                return read(select);
            }
        });
    }

    @Override
    public Optional<JobSourceEntry> findById(SourceId id) {
        Objects.requireNonNull(id, "id");
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT " + COLUMNS + " FROM job_source WHERE id = ?")) {
                select.setObject(1, id.value());
                return read(select).stream().findFirst();
            }
        });
    }

    @Override
    public void save(JobSourceEntry source) {
        Objects.requireNonNull(source, "source");
        Jdbc.run(() -> {
            int updated;
            try (PreparedStatement update = transactions.connection().prepareStatement("""
                    UPDATE job_source SET name = ?, name_key = ?, kind = ?, url = ?, permitted = ?,
                        min_interval_seconds = ?
                    WHERE id = ?
                    """)) {
                bind(update, source);
                update.setObject(7, source.id().value());
                updated = update.executeUpdate();
            }
            if (updated == 0) {
                try (PreparedStatement insert = transactions.connection().prepareStatement("""
                        INSERT INTO job_source (name, name_key, kind, url, permitted, min_interval_seconds, id,
                            sort_order)
                        VALUES (?, ?, ?, ?, ?, ?, ?, (SELECT COALESCE(MAX(sort_order), 0) + 1 FROM job_source))
                        """)) {
                    bind(insert, source);
                    insert.setObject(7, source.id().value());
                    insert.executeUpdate();
                }
            }
        });
    }

    @Override
    public void delete(SourceId id) {
        Objects.requireNonNull(id, "id");
        Jdbc.run(() -> {
            try (PreparedStatement delete = transactions.connection().prepareStatement(
                    "DELETE FROM job_source WHERE id = ?")) {
                delete.setObject(1, id.value());
                delete.executeUpdate();
            }
        });
    }

    private static void bind(PreparedStatement statement, JobSourceEntry source) throws SQLException {
        statement.setString(1, source.name());
        statement.setString(2, source.name().toLowerCase(Locale.ROOT));
        statement.setString(3, source.kind().name());
        statement.setString(4, source.url().toString());
        statement.setBoolean(5, source.permitted());
        statement.setInt(6, (int) source.minInterval().toSeconds());
    }

    private static List<JobSourceEntry> read(PreparedStatement select) throws SQLException {
        List<JobSourceEntry> sources = new ArrayList<>();
        try (ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                sources.add(new JobSourceEntry(new SourceId(rows.getObject("id", UUID.class)), rows.getString("name"),
                        SourceKind.valueOf(rows.getString("kind")), URI.create(rows.getString("url")),
                        rows.getBoolean("permitted"), Duration.ofSeconds(rows.getInt("min_interval_seconds"))));
            }
        }
        return sources;
    }
}
