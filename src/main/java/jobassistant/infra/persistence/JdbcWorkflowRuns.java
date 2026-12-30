package jobassistant.infra.persistence;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jobassistant.app.port.WorkflowRuns;
import jobassistant.domain.job.JobId;
import jobassistant.domain.workflow.RunId;
import jobassistant.domain.workflow.RunState;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;

/** Workflow runs in {@code workflow_run} (migration V9). */
public final class JdbcWorkflowRuns implements WorkflowRuns {

    private static final String SELECT =
            "SELECT id, workflow, started_by, job_id, state, started_at, ended_at, message FROM workflow_run ";

    private final JdbcTransactions transactions;

    public JdbcWorkflowRuns(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public void save(WorkflowRun run) {
        Objects.requireNonNull(run, "run");
        Jdbc.run(() -> {
            try (PreparedStatement merge = transactions.connection().prepareStatement("""
                    MERGE INTO workflow_run (id, workflow, started_by, job_id, state, started_at, ended_at, message)
                    KEY (id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """)) {
                merge.setObject(1, run.id().value());
                merge.setString(2, run.workflow().name());
                merge.setString(3, run.startedBy().name());
                merge.setObject(4, run.job().map(JobId::value).orElse(null));
                merge.setString(5, run.state().name());
                merge.setObject(6, Jdbc.utc(run.startedAt()));
                merge.setObject(7, run.endedAt().map(Jdbc::utc).orElse(null));
                merge.setString(8, run.message());
                merge.executeUpdate();
            }
        });
    }

    @Override
    public List<WorkflowRun> latest(int limit) {
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    SELECT + "ORDER BY started_at DESC, id FETCH FIRST ? ROWS ONLY")) {
                select.setInt(1, limit);
                return read(select);
            }
        });
    }

    @Override
    public List<WorkflowRun> unfinished() {
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    SELECT + "WHERE state = 'RUNNING' ORDER BY started_at, id")) {
                return read(select);
            }
        });
    }

    @Override
    public Optional<Instant> lastStart(Workflow workflow) {
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT MAX(started_at) FROM workflow_run WHERE workflow = ? AND job_id IS NULL")) {
                select.setString(1, workflow.name());
                try (ResultSet rows = select.executeQuery()) {
                    rows.next();
                    return Optional.ofNullable(rows.getObject(1, OffsetDateTime.class)).map(Jdbc::instant);
                }
            }
        });
    }

    private static List<WorkflowRun> read(PreparedStatement select) throws SQLException {
        List<WorkflowRun> runs = new ArrayList<>();
        try (ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                runs.add(new WorkflowRun(new RunId(rows.getObject("id", UUID.class)),
                        Workflow.valueOf(rows.getString("workflow")), StartedBy.valueOf(rows.getString("started_by")),
                        Optional.ofNullable(rows.getObject("job_id", UUID.class)).map(JobId::new),
                        RunState.valueOf(rows.getString("state")),
                        Jdbc.instant(rows.getObject("started_at", OffsetDateTime.class)),
                        Optional.ofNullable(rows.getObject("ended_at", OffsetDateTime.class)).map(Jdbc::instant),
                        rows.getString("message")));
            }
        }
        return runs;
    }
}
