package jobassistant.infra.persistence;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.application.Approval;
import jobassistant.domain.application.Approvals;
import jobassistant.domain.application.PackageHash;
import jobassistant.domain.application.PackageId;

/** The user's approvals in {@code application_approval} (migration V10). Joins a running transaction. */
public final class JdbcApprovals implements Approvals {

    private final JdbcTransactions transactions;

    public JdbcApprovals(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public void save(Approval approval) {
        Objects.requireNonNull(approval, "approval");
        transactions.run(() -> Jdbc.run(() -> {
            try (PreparedStatement merge = transactions.connection().prepareStatement("""
                    MERGE INTO application_approval (application_id, package_hash, approved_at)
                    KEY (application_id) VALUES (?, ?, ?)
                    """)) {
                merge.setObject(1, approval.application().value());
                merge.setString(2, approval.hash().value());
                merge.setObject(3, Jdbc.utc(approval.approvedAt()));
                merge.executeUpdate();
            }
        }));
    }

    @Override
    public Optional<Approval> find(PackageId application) {
        Objects.requireNonNull(application, "application");
        return transactions.inTransaction(() -> Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT package_hash, approved_at FROM application_approval WHERE application_id = ?")) {
                select.setObject(1, application.value());
                try (ResultSet rows = select.executeQuery()) {
                    return rows.next() ? Optional.of(Approval.restore(application,
                            new PackageHash(rows.getString("package_hash")),
                            Jdbc.instant(rows.getObject("approved_at", OffsetDateTime.class)))) : Optional.empty();
                }
            }
        }));
    }
}
