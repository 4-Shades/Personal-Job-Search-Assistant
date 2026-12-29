package jobassistant.infra.persistence;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import jobassistant.app.port.TargetsRepository;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.profile.JobTargets;

/** Job targets in {@code target_role}, {@code target_location} and {@code target_work_arrangement}. */
public final class JdbcTargetsRepository implements TargetsRepository {

    private final JdbcTransactions transactions;

    public JdbcTargetsRepository(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public JobTargets load() {
        return Jdbc.call(() -> {
            List<String> roles = texts("SELECT title FROM target_role ORDER BY sort_order");
            List<String> locations = texts("SELECT location FROM target_location ORDER BY sort_order");
            Set<WorkArrangement> arrangements = EnumSet.noneOf(WorkArrangement.class);
            for (String name : texts("SELECT arrangement FROM target_work_arrangement")) {
                arrangements.add(WorkArrangement.valueOf(name));
            }
            return new JobTargets(roles, locations, arrangements);
        });
    }

    @Override
    public void save(JobTargets targets) {
        Objects.requireNonNull(targets, "targets");
        Jdbc.run(() -> {
            for (String table : List.of("target_role", "target_location", "target_work_arrangement")) {
                try (PreparedStatement delete = transactions.connection().prepareStatement("DELETE FROM " + table)) {
                    delete.executeUpdate();
                }
            }
            insertOrdered("INSERT INTO target_role (id, title, sort_order) VALUES (?, ?, ?)", targets.roles());
            insertOrdered("INSERT INTO target_location (id, location, sort_order) VALUES (?, ?, ?)",
                    targets.locations());
            try (PreparedStatement insert = transactions.connection().prepareStatement(
                    "INSERT INTO target_work_arrangement (arrangement) VALUES (?)")) {
                for (WorkArrangement arrangement : targets.arrangements()) {
                    insert.setString(1, arrangement.name());
                    insert.executeUpdate();
                }
            }
        });
    }

    private List<String> texts(String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (PreparedStatement select = transactions.connection().prepareStatement(sql);
                ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }

    private void insertOrdered(String sql, List<String> values) throws SQLException {
        try (PreparedStatement insert = transactions.connection().prepareStatement(sql)) {
            for (int i = 0; i < values.size(); i++) {
                insert.setObject(1, UUID.randomUUID());
                insert.setString(2, values.get(i));
                insert.setInt(3, i);
                insert.executeUpdate();
            }
        }
    }
}
