package jobassistant.infra.persistence;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import jobassistant.app.port.DuplicateReviews;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.JobPair;
import jobassistant.domain.job.MergedIdentity;

/** Duplicate decisions in {@code job_not_duplicate} and {@code job_merged_identity} (migration V6). */
public final class JdbcDuplicateReviews implements DuplicateReviews {

    private final JdbcTransactions transactions;

    public JdbcDuplicateReviews(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public Set<JobPair> notDuplicates() {
        return Jdbc.call(() -> {
            Set<JobPair> pairs = new LinkedHashSet<>();
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT first_job, second_job FROM job_not_duplicate");
                    ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    pairs.add(JobPair.of(new JobId(rows.getObject(1, UUID.class)),
                            new JobId(rows.getObject(2, UUID.class))));
                }
            }
            return Set.copyOf(pairs);
        });
    }

    @Override
    public void markNotDuplicate(JobPair pair) {
        Objects.requireNonNull(pair, "pair");
        Jdbc.run(() -> {
            try (PreparedStatement merge = transactions.connection().prepareStatement(
                    "MERGE INTO job_not_duplicate (first_job, second_job) KEY (first_job, second_job) VALUES (?, ?)")) {
                merge.setObject(1, pair.first().value());
                merge.setObject(2, pair.second().value());
                merge.executeUpdate();
            }
        });
    }

    @Override
    public List<MergedIdentity> mergedIdentities() {
        return Jdbc.call(() -> {
            List<MergedIdentity> identities = new ArrayList<>();
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT kept_job, source, source_job_id, normalized_url FROM job_merged_identity");
                    ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    identities.add(new MergedIdentity(new JobId(rows.getObject(1, UUID.class)), rows.getString(2),
                            Optional.ofNullable(rows.getString(3)), Optional.ofNullable(rows.getString(4))));
                }
            }
            return List.copyOf(identities);
        });
    }

    @Override
    public void recordMerged(MergedIdentity identity) {
        Objects.requireNonNull(identity, "identity");
        Jdbc.run(() -> {
            try (PreparedStatement insert = transactions.connection().prepareStatement("""
                    INSERT INTO job_merged_identity (id, kept_job, source, source_job_id, normalized_url)
                    VALUES (?, ?, ?, ?, ?)
                    """)) {
                insert.setObject(1, UUID.randomUUID());
                insert.setObject(2, identity.keptJob().value());
                insert.setString(3, identity.source());
                insert.setString(4, identity.sourceJobId().orElse(null));
                insert.setString(5, identity.normalizedUrl().orElse(null));
                insert.executeUpdate();
            }
        });
    }
}
