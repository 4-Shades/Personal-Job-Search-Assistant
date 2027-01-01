package jobassistant.infra.persistence;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import jobassistant.app.port.SubmissionLog;
import jobassistant.domain.application.PackageHash;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.SubmissionAttempt;
import jobassistant.domain.application.SubmissionAttempt.State;

/**
 * Submission attempts in {@code submission_attempt} (migration V10). Joins a running transaction;
 * without one, the attempt is on disk when {@link #record} returns.
 */
public final class JdbcSubmissionLog implements SubmissionLog {

    private final JdbcTransactions transactions;

    public JdbcSubmissionLog(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public void record(SubmissionAttempt attempt) {
        Objects.requireNonNull(attempt, "attempt");
        transactions.run(() -> Jdbc.run(() -> {
            try (PreparedStatement insert = transactions.connection().prepareStatement("""
                    INSERT INTO submission_attempt (application_id, package_hash, attempted_at, state)
                    VALUES (?, ?, ?, ?)
                    """)) {
                insert.setObject(1, attempt.application().value());
                insert.setString(2, attempt.hash().value());
                insert.setObject(3, Jdbc.utc(attempt.at()));
                insert.setString(4, attempt.state().name());
                insert.executeUpdate();
            }
        }));
    }

    @Override
    public List<SubmissionAttempt> of(PackageId application) {
        Objects.requireNonNull(application, "application");
        return transactions.inTransaction(() -> Jdbc.call(() -> {
            List<SubmissionAttempt> attempts = new ArrayList<>();
            try (PreparedStatement select = transactions.connection().prepareStatement("""
                    SELECT package_hash, attempted_at, state FROM submission_attempt
                    WHERE application_id = ? ORDER BY id
                    """)) {
                select.setObject(1, application.value());
                try (ResultSet rows = select.executeQuery()) {
                    while (rows.next()) {
                        attempts.add(new SubmissionAttempt(application, new PackageHash(rows.getString("package_hash")),
                                Jdbc.instant(rows.getObject("attempted_at", OffsetDateTime.class)),
                                State.valueOf(rows.getString("state"))));
                    }
                }
            }
            return attempts;
        }));
    }
}
