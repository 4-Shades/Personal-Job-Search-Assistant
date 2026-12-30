package jobassistant.infra.persistence;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import jobassistant.app.port.DocumentVersions;
import jobassistant.domain.document.Claim;
import jobassistant.domain.document.ClaimId;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.document.Section;
import jobassistant.domain.document.SectionClaim;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.job.JobId;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;

/** Document versions in the {@code document_*} tables. */
public final class JdbcDocumentVersions implements DocumentVersions {

    private final JdbcTransactions transactions;

    public JdbcDocumentVersions(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public void add(DocumentVersion version) {
        Objects.requireNonNull(version, "version");
        Jdbc.run(() -> {
            try (PreparedStatement insert = prepare("""
                    INSERT INTO document_version (id, job_id, kind, version_number, opening, closing, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """)) {
                insert.setObject(1, version.id().value());
                insert.setObject(2, version.job().value());
                insert.setString(3, version.kind().name());
                insert.setInt(4, version.number());
                insert.setString(5, version.body().opening());
                insert.setString(6, version.body().closing());
                insert.setObject(7, Jdbc.utc(version.createdAt()));
                insert.executeUpdate();
            }
            addFields(version);
            addClaims(version);
        });
    }

    private void addFields(DocumentVersion version) throws SQLException {
        try (PreparedStatement insert = prepare("""
                INSERT INTO document_field
                    (version_id, sort_order, field_kind, first_text, second_text, start_month, end_month)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)) {
            List<StructuredField> fields = version.body().fields();
            for (int order = 0; order < fields.size(); order++) {
                insert.setObject(1, version.id().value());
                insert.setInt(2, order);
                switch (fields.get(order)) {
                    case Employment job -> bind(insert, "EMPLOYMENT", job.employer(), job.title(), job.start(), job.end());
                    case Education study -> bind(insert, "EDUCATION", study.institution(), study.qualification(),
                            study.start(), study.end());
                    case Certification held -> bind(insert, "CERTIFICATION", held.name(), held.issuer(), held.issued(),
                            held.expires());
                }
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    private static void bind(PreparedStatement insert, String kind, String first, String second, YearMonth start,
            Optional<YearMonth> end) throws SQLException {
        insert.setString(3, kind);
        insert.setString(4, first);
        insert.setString(5, second);
        insert.setObject(6, start.atDay(1));
        insert.setObject(7, end.map(month -> month.atDay(1)).orElse(null));
    }

    private void addClaims(DocumentVersion version) throws SQLException {
        try (PreparedStatement claims = prepare("""
                INSERT INTO document_claim (version_id, claim_id, sort_order, section, claim_text)
                VALUES (?, ?, ?, ?, ?)
                """);
                PreparedStatement links = prepare("""
                INSERT INTO document_claim_evidence (version_id, claim_id, evidence_id) VALUES (?, ?, ?)
                """)) {
            int order = 0;
            for (SectionClaim placed : version.body().claims()) {
                Claim claim = placed.claim();
                claims.setObject(1, version.id().value());
                claims.setObject(2, claim.id().value());
                claims.setInt(3, order++);
                claims.setString(4, placed.section().name());
                claims.setString(5, claim.text());
                claims.addBatch();
                for (EvidenceId evidence : claim.evidence()) {
                    links.setObject(1, version.id().value());
                    links.setObject(2, claim.id().value());
                    links.setObject(3, evidence.value());
                    links.addBatch();
                }
            }
            claims.executeBatch();
            links.executeBatch();
        }
    }

    @Override
    public List<DocumentVersion> findByJob(JobId job) {
        Objects.requireNonNull(job, "job");
        return Jdbc.call(() -> {
            List<DocumentVersion> versions = new ArrayList<>();
            try (PreparedStatement select = prepare("""
                    SELECT id, kind, version_number, opening, closing, created_at FROM document_version
                    WHERE job_id = ? ORDER BY created_at, kind DESC, version_number
                    """)) {
                select.setObject(1, job.value());
                try (ResultSet rows = select.executeQuery()) {
                    while (rows.next()) {
                        UUID id = rows.getObject("id", UUID.class);
                        Instant createdAt = Jdbc.instant(rows.getObject("created_at", OffsetDateTime.class));
                        versions.add(new DocumentVersion(new DocumentVersionId(id), job,
                                rows.getInt("version_number"),
                                new DocumentBody(DocumentKind.valueOf(rows.getString("kind")), rows.getString("opening"),
                                        fields(id), claims(id), rows.getString("closing")),
                                createdAt));
                    }
                }
            }
            return versions;
        });
    }

    private List<StructuredField> fields(UUID version) throws SQLException {
        List<StructuredField> fields = new ArrayList<>();
        try (PreparedStatement select = prepare("""
                SELECT field_kind, first_text, second_text, start_month, end_month FROM document_field
                WHERE version_id = ? ORDER BY sort_order
                """)) {
            select.setObject(1, version);
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    String first = rows.getString("first_text");
                    String second = rows.getString("second_text");
                    YearMonth start = YearMonth.from(rows.getObject("start_month", LocalDate.class));
                    Optional<YearMonth> end = Optional.ofNullable(rows.getObject("end_month", LocalDate.class))
                            .map(YearMonth::from);
                    String kind = rows.getString("field_kind");
                    fields.add(switch (kind) {
                        case "EMPLOYMENT" -> new Employment(first, second, start, end);
                        case "EDUCATION" -> new Education(first, second, start, end);
                        case "CERTIFICATION" -> new Certification(first, second, start, end);
                        default -> throw new PersistenceException("Unknown document field kind " + kind);
                    });
                }
            }
        }
        return fields;
    }

    private List<SectionClaim> claims(UUID version) throws SQLException {
        Map<UUID, Set<EvidenceId>> links = new HashMap<>();
        try (PreparedStatement select = prepare(
                "SELECT claim_id, evidence_id FROM document_claim_evidence WHERE version_id = ?")) {
            select.setObject(1, version);
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    links.computeIfAbsent(rows.getObject("claim_id", UUID.class), id -> new HashSet<>())
                            .add(new EvidenceId(rows.getObject("evidence_id", UUID.class)));
                }
            }
        }
        List<SectionClaim> claims = new ArrayList<>();
        try (PreparedStatement select = prepare("""
                SELECT claim_id, section, claim_text FROM document_claim WHERE version_id = ? ORDER BY sort_order
                """)) {
            select.setObject(1, version);
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    UUID id = rows.getObject("claim_id", UUID.class);
                    claims.add(new SectionClaim(Section.valueOf(rows.getString("section")),
                            new Claim(new ClaimId(id), rows.getString("claim_text"), links.getOrDefault(id, Set.of()))));
                }
            }
        }
        return claims;
    }

    @Override
    public void moveAll(JobId from, JobId to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Jdbc.run(() -> {
            for (DocumentKind kind : DocumentKind.values()) {
                int last;
                try (PreparedStatement select = prepare(
                        "SELECT COALESCE(MAX(version_number), 0) FROM document_version WHERE job_id = ? AND kind = ?")) {
                    select.setObject(1, to.value());
                    select.setString(2, kind.name());
                    try (ResultSet rows = select.executeQuery()) {
                        rows.next();
                        last = rows.getInt(1);
                    }
                }
                try (PreparedStatement update = prepare("""
                        UPDATE document_version SET job_id = ?, version_number = version_number + ?
                        WHERE job_id = ? AND kind = ?
                        """)) {
                    update.setObject(1, to.value());
                    update.setInt(2, last);
                    update.setObject(3, from.value());
                    update.setString(4, kind.name());
                    update.executeUpdate();
                }
            }
        });
    }

    private PreparedStatement prepare(String sql) throws SQLException {
        return transactions.connection().prepareStatement(sql);
    }
}
