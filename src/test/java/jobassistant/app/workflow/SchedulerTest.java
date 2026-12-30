package jobassistant.app.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import jobassistant.domain.job.JobId;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 5, the schedule scenarios; test list 6.9. */
@Tag("SRS-20")
@Tag("SRS-60")
@DisplayName("Scheduler")
class SchedulerTest {

    private final WorkflowsFixture app = new WorkflowsFixture();

    private void every(Workflow workflow, int hours) {
        app.scheduler.save(Map.of(workflow, new Schedule(true, Duration.ofHours(hours))));
    }

    @Test
    @DisplayName("Scenario: discovery every 6 hours, last run at 06:00, starts when the clock reads 12:00")
    void runsWhenDue() {
        app.workflows.run(Workflow.DISCOVERY, StartedBy.USER);
        every(Workflow.DISCOVERY, 6);

        app.clock.advance(Duration.ofHours(6).minusSeconds(1));
        assertThat(app.scheduler.runDue()).isEmpty();
        app.clock.advance(Duration.ofSeconds(1));

        assertThat(app.scheduler.next(Workflow.DISCOVERY)).hasValue(Instant.parse("2027-01-05T12:00:00Z"));
        assertThat(app.scheduler.runDue()).singleElement().satisfies(run -> {
            assertThat(run.workflow()).isEqualTo(Workflow.DISCOVERY);
            assertThat(run.startedBy()).isEqualTo(StartedBy.SCHEDULE);
        });
        assertThat(app.scheduler.runDue()).isEmpty();
    }

    @Test
    @DisplayName("Scenario: after 14 hours closed, exactly one run starts, and the next is a full interval later")
    void runsDueTaskOnceAfterMissedIntervals() {
        every(Workflow.DISCOVERY, 6);
        app.scheduler.runDue();
        app.clock.advance(Duration.ofHours(14));

        assertThat(app.scheduler.runDue()).hasSize(1);
        assertThat(app.scheduler.runDue()).isEmpty();
        app.clock.advance(Duration.ofHours(6).minusSeconds(1));
        assertThat(app.scheduler.runDue()).isEmpty();
    }

    @Test
    @DisplayName("nothing runs by itself until it is switched on")
    void offAtFirst() {
        assertThat(app.scheduler.runDue()).isEmpty();
        assertThat(app.scheduler.schedules()).hasSize(3).allSatisfy((workflow, schedule) ->
                assertThat(schedule.enabled()).isFalse());
    }

    @Test
    @DisplayName("analysis runs after discovery in the same check, so it finds the new jobs")
    void inOrder() {
        app.source();
        app.http.page(WorkflowsFixture.FEED, "application/rss+xml", WorkflowsFixture.rows(1, 2));
        every(Workflow.ANALYSIS, 1);
        every(Workflow.DISCOVERY, 1);

        assertThat(app.scheduler.runDue()).extracting(WorkflowRun::workflow)
                .containsExactly(Workflow.DISCOVERY, Workflow.ANALYSIS);
        assertThat(app.analyzed).containsExactlyInAnyOrder("Description 1", "Description 2");
    }

    @Test
    @DisplayName("analyzing one job by hand does not put off the scheduled analysis; a failed run does, until the next interval")
    void whatCounts() {
        every(Workflow.ANALYSIS, 6);
        app.scheduler.runDue();
        app.clock.advance(Duration.ofHours(5));
        JobId job = app.waitingJob("Tester").id();
        app.workflows.analyze(job, attempt -> { });
        app.waitingJob("Developer");
        app.modelCallsLeft = 0;
        app.clock.advance(Duration.ofHours(1));

        assertThat(app.scheduler.runDue()).singleElement().matches(WorkflowRun::hasFailed);
        assertThat(app.scheduler.runDue()).as("no storm of retries").isEmpty();
        assertThat(app.vault.workflowRuns().lastStart(Workflow.ANALYSIS)).isEqualTo(Optional.of(app.clock.instant()));
    }
}
