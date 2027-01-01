package jobassistant.infra.persistence;

import java.net.URI;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jobassistant.app.port.Applications;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.PackagedDocument;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.job.JobId;

/** Applications in the {@code application} tables (migration V10). */
public final class JdbcApplications implements Applications {

    private static final String SELECT =
            "SELECT id, job_id, revision, destination, prepared_at, applied_at FROM application ";

    private final JdbcTransactions transactions;

    public JdbcApplications(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public void save(Application application) {
        Objects.requireNonNull(application, "application");
        Jdbc.run(() -> {
            ApplicationPackage content = application.content();
            try (PreparedStatement merge = prepare("""
                    MERGE INTO application (id, job_id, revision, destination, prepared_at, applied_at)
                    KEY (id) VALUES (?, ?, ?, ?, ?, ?)
                    """)) {
                merge.setObject(1, content.id().value());
                merge.setObject(2, content.job().value());
                merge.setLong(3, content.revision());
                merge.setString(4, content.destination().map(URI::toString).orElse(null));
                merge.setObject(5, Jdbc.utc(application.preparedAt()));
                merge.setObject(6, application.appliedAt().map(Jdbc::utc).orElse(null));
                merge.executeUpdate();
            }
            replaceDocuments(content);
            replaceFields(content);
        });
    }

    private void replaceDocuments(ApplicationPackage content) throws SQLException {
        deleteFrom("application_document", content.id());
        try (PreparedStatement insert = prepare("""
                INSERT INTO application_document (application_id, sort_order, kind, version_id, content)
                VALUES (?, ?, ?, ?, ?)
                """)) {
            int order = 0;
            for (PackagedDocument document : content.documents()) {
                insert.setObject(1, content.id().value());
                insert.setInt(2, order++);
                insert.setString(3, document.kind().name());
                insert.setObject(4, document.version().value());
                insert.setBytes(5, document.content());
                insert.executeUpdate();
            }
        }
    }

    private void replaceFields(ApplicationPackage content) throws SQLException {
        deleteFrom("application_field", content.id());
        try (PreparedStatement insert = prepare(
                "INSERT INTO application_field (application_id, field_name, field_value) VALUES (?, ?, ?)")) {
            for (Map.Entry<String, String> field : content.fields().entrySet()) {
                insert.setObject(1, content.id().value());
                insert.setString(2, field.getKey());
                insert.setString(3, field.getValue());
                insert.executeUpdate();
            }
        }
    }

    private void deleteFrom(String table, PackageId id) throws SQLException {
        try (PreparedStatement delete = prepare("DELETE FROM " + table + " WHERE application_id = ?")) {
            delete.setObject(1, id.value());
            delete.executeUpdate();
        }
    }

    @Override
    public Optional<Application> find(PackageId id) {
        Objects.requireNonNull(id, "id");
        return Jdbc.call(() -> {
            try (PreparedStatement select = prepare(SELECT + "WHERE id = ?")) {
                select.setObject(1, id.value());
                return read(select).stream().findFirst();
            }
        });
    }

    @Override
    public List<Application> findAll() {
        return Jdbc.call(() -> {
            try (PreparedStatement select = prepare(SELECT + "ORDER BY prepared_at DESC, id")) {
                return read(select);
            }
        });
    }

    @Override
    public void moveAll(JobId from, JobId to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Jdbc.run(() -> {
            try (PreparedStatement update = prepare("UPDATE application SET job_id = ? WHERE job_id = ?")) {
                update.setObject(1, to.value());
                update.setObject(2, from.value());
                update.executeUpdate();
            }
        });
    }

    private List<Application> read(PreparedStatement select) throws SQLException {
        List<Application> applications = new ArrayList<>();
        try (ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                PackageId id = new PackageId(rows.getObject("id", UUID.class));
                ApplicationPackage content = ApplicationPackage.restore(id,
                        new JobId(rows.getObject("job_id", UUID.class)), rows.getLong("revision"),
                        Optional.ofNullable(rows.getString("destination")).map(URI::create), documents(id), fields(id));
                applications.add(new Application(content,
                        Jdbc.instant(rows.getObject("prepared_at", OffsetDateTime.class)),
                        Optional.ofNullable(rows.getObject("applied_at", OffsetDateTime.class)).map(Jdbc::instant)));
            }
        }
        return applications;
    }

    private List<PackagedDocument> documents(PackageId id) throws SQLException {
        List<PackagedDocument> documents = new ArrayList<>();
        try (PreparedStatement select = prepare("""
                SELECT kind, version_id, content FROM application_document
                WHERE application_id = ? ORDER BY sort_order
                """)) {
            select.setObject(1, id.value());
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    documents.add(new PackagedDocument(DocumentKind.valueOf(rows.getString("kind")),
                            new DocumentVersionId(rows.getObject("version_id", UUID.class)), rows.getBytes("content")));
                }
            }
        }
        return documents;
    }

    private Map<String, String> fields(PackageId id) throws SQLException {
        Map<String, String> fields = new HashMap<>();
        try (PreparedStatement select = prepare(
                "SELECT field_name, field_value FROM application_field WHERE application_id = ?")) {
            select.setObject(1, id.value());
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    fields.put(rows.getString("field_name"), rows.getString("field_value"));
                }
            }
        }
        return fields;
    }

    private PreparedStatement prepare(String sql) throws SQLException {
        return transactions.connection().prepareStatement(sql);
    }
}
