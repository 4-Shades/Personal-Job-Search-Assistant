package jobassistant.app.workflow;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.app.port.WorkflowRuns;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;

/**
 * Runs what is due (SRS-20, SRS-60). It keeps nothing in memory: what is due follows from the
 * schedule and the last recorded run, so it is right after a restart and after the computer slept.
 */
public final class Scheduler {

    private final Transactions transactions;
    private final SettingsRepository settings;
    private final WorkflowRuns runs;
    private final Workflows workflows;
    private final Clock clock;

    public Scheduler(Transactions transactions, SettingsRepository settings, WorkflowRuns runs, Workflows workflows,
            Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.runs = Objects.requireNonNull(runs, "runs");
        this.workflows = Objects.requireNonNull(workflows, "workflows");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Runs each workflow that is due, once, so that analysis finds what discovery just saved. */
    public synchronized List<WorkflowRun> runDue() {
        List<WorkflowRun> done = new ArrayList<>();
        for (Workflow workflow : Workflow.values()) {
            boolean due = transactions.inTransaction(() ->
                    settings.schedule(workflow).isDue(runs.lastStart(workflow), clock.instant()));
            if (due) {
                done.add(workflows.run(workflow, StartedBy.SCHEDULE));
            }
        }
        return done;
    }

    public Map<Workflow, Schedule> schedules() {
        return transactions.inTransaction(() -> {
            Map<Workflow, Schedule> all = new EnumMap<>(Workflow.class);
            for (Workflow workflow : Workflow.values()) {
                all.put(workflow, settings.schedule(workflow));
            }
            return all;
        });
    }

    public void save(Map<Workflow, Schedule> schedules) {
        transactions.run(() -> schedules.forEach(settings::saveSchedule));
    }

    /** When the workflow runs next; empty when it is switched off. */
    public Optional<Instant> next(Workflow workflow) {
        return transactions.inTransaction(() ->
                settings.schedule(workflow).next(runs.lastStart(workflow), clock.instant()));
    }
}
