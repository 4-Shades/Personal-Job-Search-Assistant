package jobassistant.infra.persistence;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;

/** Evidence items in the {@code evidence_item} table. */
public final class JdbcEvidenceRepository implements EvidenceRepository {

    private static final String COLUMNS = "id, item_type, item_text, source_kind, source_name, status";

    private final JdbcTransactions transactions;
    private final Clock clock;

    public JdbcEvidenceRepository(JdbcTransactions transactions, Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public void save(EvidenceItem item) {
        Objects.requireNonNull(item, "item");
        OffsetDateTime now = Jdbc.utc(clock.instant());
        Jdbc.run(() -> {
            int updated;
            try (PreparedStatement update = transactions.connection().prepareStatement("""
                    UPDATE evidence_item
                    SET item_type = ?, item_text = ?, source_kind = ?, source_name = ?, status = ?, updated_at = ?
                    WHERE id = ?
                    """)) {
                bind(update, item);
                update.setObject(6, now);
                update.setObject(7, item.id().value());
                updated = update.executeUpdate();
            }
            if (updated == 0) {
                try (PreparedStatement insert = transactions.connection().prepareStatement("""
                        INSERT INTO evidence_item
                            (item_type, item_text, source_kind, source_name, status, created_at, updated_at, id)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """)) {
                    bind(insert, item);
                    insert.setObject(6, now);
                    insert.setObject(7, now);
                    insert.setObject(8, item.id().value());
                    insert.executeUpdate();
                }
            }
        });
    }

    @Override
    public Optional<EvidenceItem> findById(EvidenceId id) {
        Objects.requireNonNull(id, "id");
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT " + COLUMNS + " FROM evidence_item WHERE id = ?")) {
                select.setObject(1, id.value());
                return read(select).stream().findFirst();
            }
        });
    }

    @Override
    public List<EvidenceItem> findAll() {
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT " + COLUMNS + " FROM evidence_item ORDER BY created_at, id")) {
                return read(select);
            }
        });
    }

    @Override
    public void delete(EvidenceId id) {
        Objects.requireNonNull(id, "id");
        Jdbc.run(() -> {
            try (PreparedStatement delete = transactions.connection().prepareStatement(
                    "DELETE FROM evidence_item WHERE id = ?")) {
                delete.setObject(1, id.value());
                delete.executeUpdate();
            }
        });
    }

    /** Parameters 1 to 5: type, text, source kind, source name, status. */
    private static void bind(PreparedStatement statement, EvidenceItem item) throws SQLException {
        statement.setString(1, item.type().name());
        statement.setString(2, item.text());
        switch (item.source()) {
            case EvidenceSource.EnteredByUser user -> {
                statement.setString(3, "USER");
                statement.setString(4, null);
            }
            case EvidenceSource.Document document -> {
                statement.setString(3, "DOCUMENT");
                statement.setString(4, document.fileName());
            }
            case EvidenceSource.Repository repository -> {
                statement.setString(3, "REPOSITORY");
                statement.setString(4, repository.name());
            }
        }
        statement.setString(5, item.status().name());
    }

    private static List<EvidenceItem> read(PreparedStatement select) throws SQLException {
        List<EvidenceItem> items = new ArrayList<>();
        try (ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                items.add(EvidenceItem.restore(
                        new EvidenceId(rows.getObject("id", UUID.class)),
                        EvidenceType.valueOf(rows.getString("item_type")),
                        rows.getString("item_text"),
                        source(rows.getString("source_kind"), rows.getString("source_name")),
                        EvidenceStatus.valueOf(rows.getString("status"))));
            }
        }
        return items;
    }

    private static EvidenceSource source(String kind, String name) {
        return switch (kind) {
            case "USER" -> EvidenceSource.enteredByUser();
            case "DOCUMENT" -> EvidenceSource.document(name);
            case "REPOSITORY" -> EvidenceSource.repository(name);
            default -> throw new PersistenceException("Unknown evidence source kind " + kind);
        };
    }
}
