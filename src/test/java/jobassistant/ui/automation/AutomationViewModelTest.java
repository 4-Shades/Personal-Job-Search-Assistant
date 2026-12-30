package jobassistant.ui.automation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.workflow.RunRecorder;
import jobassistant.app.workflow.WorkflowsFixture;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SRS-20")
@Tag("SRS-60")
@Tag("SRS-64")
@DisplayName("Automation view model")
class AutomationViewModelTest {

    private final WorkflowsFixture app = new WorkflowsFixture();
    private final List<Workflow> changed = new ArrayList<>();
    private Runnable tick = () -> { };
    private boolean stopped;
    private final List<SkipNotice> left = new ArrayList<>();

    private AutomationViewModel open(Executor executor) {
        AutomationViewModel model = new AutomationViewModel(app.scheduler, app.workflows, app.recorder,
                () -> {
                    List<SkipNotice> taken = List.copyOf(left);
                    left.clear();
                    return taken;
                },
                (period, task) -> {
                    assertThat(period).isEqualTo(Duration.ofSeconds(30));
                    tick = task;
                    return () -> stopped = true;
                }, executor, Runnable::run, ZoneOffset.UTC, changed::add);
        app.listener = model;
        model.start();
        return model;
    }

    private AutomationViewModel open() {
        return open(Runnable::run);
    }

    private static ScheduleForm form(AutomationViewModel model, Workflow workflow) {
        return model.schedules().stream().filter(form -> form.workflow() == workflow).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("a schedule that is switched on runs at once, then again when a tick finds it due")
    void schedule() {
        AutomationViewModel model = open();
        ScheduleForm discovery = form(model, Workflow.DISCOVERY);
        assertThat(discovery.next().get()).isEqualTo("Off");

        discovery.enabled().set(true);
        discovery.unit().set(ScheduleForm.Unit.MINUTES);
        discovery.every().set("15");
        model.save();

        assertThat(model.message().get()).isEqualTo("Schedules saved.");
        assertThat(model.runs()).singleElement().satisfies(row -> {
            assertThat(row.startedBy()).isEqualTo("Schedule");
            assertThat(row.state()).isEqualTo("Succeeded");
        });
        assertThat(discovery.next().get()).isEqualTo("Next run: 2027-01-05 06:15");
        tick.run();
        assertThat(model.runs()).hasSize(1);
        app.clock.advance(Duration.ofMinutes(15));
        tick.run();
        assertThat(model.runs()).hasSize(2);
        assertThat(changed).containsExactly(Workflow.DISCOVERY, Workflow.DISCOVERY);
    }

    @Test
    @DisplayName("one wrong interval saves none of the schedules")
    void wrongInterval() {
        AutomationViewModel model = open();
        form(model, Workflow.DISCOVERY).enabled().set(true);
        form(model, Workflow.ANALYSIS).every().set("soon");
        model.save();
        assertThat(model.message().get()).isEqualTo("Job analysis: enter a whole number of minutes or hours");

        form(model, Workflow.ANALYSIS).every().set("0");
        model.save();
        assertThat(model.message().get()).isEqualTo("Job analysis: " + Schedule.INTERVAL_MESSAGE);
        assertThat(app.scheduler.schedules()).containsEntry(Workflow.DISCOVERY, Schedule.off());
        assertThat(model.runs()).isEmpty();
    }

    @Test
    @DisplayName("a failed run gives a notice until it is dismissed, and can be retried from the log")
    void failure() {
        app.source();
        app.serverError(WorkflowsFixture.FEED);
        AutomationViewModel model = open();

        model.runNow(Workflow.DISCOVERY);

        assertThat(model.notice().get()).startsWith("Job discovery failed at 2027-01-05 06:00. ").contains("status 500");
        model.dismissNotice();
        assertThat(model.notice().get()).isEmpty();
        assertThat(model.canRetry().get()).isFalse();
        model.selectFailed();
        assertThat(model.canRetry().get()).isTrue();
        app.http.page(WorkflowsFixture.FEED, "application/rss+xml", WorkflowsFixture.rows(1, 2));
        app.clock.advance(Duration.ofMinutes(1));
        model.retry();

        assertThat(model.runs()).extracting(RunRow::startedBy, RunRow::state)
                .containsExactly(tuple("Retry", "Succeeded"),
                        tuple("You", "Failed"));
        assertThat(model.notice().get()).isEmpty();
    }

    @Test
    @DisplayName("opening the vault reports the run that was cut off and catches up once")
    void start() {
        app.vault.workflowRuns().save(WorkflowRun.start(Workflow.DISCOVERY, StartedBy.SCHEDULE, Optional.empty(),
                app.clock.instant()));
        app.scheduler.save(Map.of(Workflow.DISCOVERY, new Schedule(true, Duration.ofHours(6))));
        app.clock.advance(Duration.ofHours(14));

        AutomationViewModel model = open();

        assertThat(model.notice().get()).contains(RunRecorder.INTERRUPTED);
        assertThat(model.runs()).extracting(RunRow::state).containsExactly("Succeeded", "Failed");
    }

    @Test
    @Tag("SRS-63")
    @DisplayName("skipped headless runs are announced once per reason and counted in the tab, and never hide a failed run")
    void skipped() {
        left.add(new SkipNotice(Instant.parse("2027-01-05T05:00:00Z"), SkipNotice.Reason.ALREADY_OPEN));
        AutomationViewModel model = open();
        assertThat(model.notice().get()).isEqualTo(model.skipped().get()).isEqualTo("A scheduled run without a window"
                + " was skipped at 2027-01-05 05:00, because the application was already open. It runs what is due"
                + " itself.");

        model.dismissNotice();
        left.add(new SkipNotice(Instant.parse("2027-01-05T06:00:00Z"), SkipNotice.Reason.ALREADY_OPEN));
        tick.run();
        assertThat(model.notice().get()).as("announced already").isEmpty();
        assertThat(model.skipped().get()).startsWith("2 scheduled runs").contains("the last at 2027-01-05 06:00");

        app.source();
        app.serverError(WorkflowsFixture.FEED);
        model.runNow(Workflow.DISCOVERY);
        left.add(new SkipNotice(Instant.parse("2027-01-05T07:00:00Z"), SkipNotice.Reason.NOT_UNLOCKED));
        tick.run();
        assertThat(model.notice().get()).startsWith("Job discovery failed");
        model.dismissNotice();
        tick.run();
        assertThat(model.notice().get()).contains("the passphrase was missing or wrong");
    }

    @Test
    @Tag("SRS-62")
    @DisplayName("a run that failed while no window was open is reported when the vault is unlocked, until one succeeds")
    void failedWhileClosed() {
        app.source();
        app.serverError(WorkflowsFixture.FEED);
        WorkflowRun failed = app.workflows.run(Workflow.DISCOVERY, StartedBy.SCHEDULE);

        assertThat(open().notice().get()).startsWith("Job discovery failed at 2027-01-05 06:00. ");

        app.http.page(WorkflowsFixture.FEED, "application/rss+xml", WorkflowsFixture.rows(1, 2));
        app.clock.advance(Duration.ofMinutes(1));
        app.workflows.retry(failed);
        assertThat(open().notice().get()).isEmpty();
    }

    @Test
    @DisplayName("ticks during a long run do not pile up, and nothing starts after closing")
    void ticksAndClosing() {
        Deque<Runnable> waiting = new ArrayDeque<>();
        AutomationViewModel model = open(waiting::add);
        tick.run();
        tick.run();
        assertThat(waiting).hasSize(1);

        waiting.remove().run();
        tick.run();
        assertThat(waiting).hasSize(1);
        app.scheduler.save(Map.of(Workflow.DISCOVERY, new Schedule(true, Duration.ofHours(6))));
        model.close();
        waiting.remove().run();

        assertThat(stopped).isTrue();
        assertThat(app.vault.workflowRuns().latest(10)).isEmpty();
    }
}
