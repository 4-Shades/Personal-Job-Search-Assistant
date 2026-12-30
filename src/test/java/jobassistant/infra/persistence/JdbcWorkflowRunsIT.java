package jobassistant.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import jobassistant.domain.job.JobId;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs and schedules survive a restart (SRS-20, SRS-64, migration V9). */
@Tag("integration")
@Tag("SRS-20")
@Tag("SRS-64")
@DisplayName("Workflow run repository")
class JdbcWorkflowRunsIT {

    private static final Instant SIX = Instant.parse("2027-01-05T06:00:00.123456789Z");

    @TempDir
    Path folder;

    @Test
    @DisplayName("runs come back as saved, newest first; runs for one job do not count as the last run")
    void roundTrip() {
        WorkflowRun discovery = WorkflowRun.start(Workflow.DISCOVERY, StartedBy.SCHEDULE, Optional.empty(), SIX);
        WorkflowRun failed = discovery.failed(SIX.plusSeconds(3), "x".repeat(3_000));
        WorkflowRun forJob = WorkflowRun.start(Workflow.ANALYSIS, StartedBy.USER, Optional.of(JobId.random()),
                SIX.plusSeconds(60));
        try (H2Vault vault = VaultFixture.create(folder)) {
            JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
            JdbcWorkflowRuns runs = new JdbcWorkflowRuns(transactions);
            transactions.run(() -> {
                runs.save(discovery);
                runs.save(forJob);
                runs.save(failed);
            });
        }
        try (H2Vault vault = VaultFixture.open(folder)) {
            JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
            JdbcWorkflowRuns runs = new JdbcWorkflowRuns(transactions);

            assertThat(transactions.inTransaction(() -> runs.latest(10))).containsExactly(forJob, failed);
            assertThat(transactions.inTransaction(() -> runs.latest(1))).containsExactly(forJob);
            assertThat(transactions.inTransaction(runs::unfinished)).containsExactly(forJob);
            assertThat(transactions.inTransaction(() -> runs.lastStart(Workflow.DISCOVERY))).hasValue(SIX);
            assertThat(transactions.inTransaction(() -> runs.lastStart(Workflow.ANALYSIS))).isEmpty();
        }
    }

    @Test
    @DisplayName("schedules are off at first, and come back as saved")
    void schedules() {
        try (H2Vault vault = VaultFixture.create(folder)) {
            JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
            JdbcSettingsRepository settings = new JdbcSettingsRepository(transactions);
            Schedule chosen = new Schedule(true, Duration.ofMinutes(45));

            transactions.run(() -> settings.saveSchedule(Workflow.ANALYSIS, chosen));

            assertThat(transactions.inTransaction(() -> settings.schedule(Workflow.ANALYSIS))).isEqualTo(chosen);
            assertThat(transactions.inTransaction(() -> settings.schedule(Workflow.DISCOVERY)))
                    .isEqualTo(Schedule.off());
        }
    }
}
