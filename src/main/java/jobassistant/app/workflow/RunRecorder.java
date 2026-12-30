package jobassistant.app.workflow;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import jobassistant.app.port.Notifier;
import jobassistant.app.port.Transactions;
import jobassistant.app.port.WorkflowRuns;
import jobassistant.domain.job.JobId;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;

/**
 * Records every run: its start before the work begins, then its end (SRS-64). A run that was cut off
 * is therefore still in the log, and {@link #endInterrupted} marks it as failed at the next start.
 */
public final class RunRecorder {

    public static final String INTERRUPTED = "The application was closed before the run ended. What it had saved is kept.";

    private final Transactions transactions;
    private final WorkflowRuns runs;
    private final Notifier notifier;
    private final Clock clock;

    public RunRecorder(Transactions transactions, WorkflowRuns runs, Notifier notifier, Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.runs = Objects.requireNonNull(runs, "runs");
        this.notifier = Objects.requireNonNull(notifier, "notifier");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    WorkflowRun record(Workflow workflow, StartedBy startedBy, Optional<JobId> job, Supplier<RunResult> work) {
        WorkflowRun run = save(WorkflowRun.start(workflow, startedBy, job, clock.instant()));
        RunResult result;
        try {
            result = work.get();
        } catch (RuntimeException e) {
            result = RunResult.failure("Unexpected error: "
                    + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
        WorkflowRun ended = save(result.succeeded() ? run.succeeded(clock.instant(), result.message())
                : run.failed(clock.instant(), result.message()));
        if (ended.hasFailed()) {
            notifier.runFailed(ended);
        }
        return ended;
    }

    /** Call once at start, before anything runs. */
    public void endInterrupted() {
        List<WorkflowRun> interrupted = transactions.inTransaction(() -> runs.unfinished().stream()
                .map(run -> run.failed(clock.instant(), INTERRUPTED)).toList());
        interrupted.forEach(this::save);
        interrupted.forEach(notifier::runFailed);
    }

    public List<WorkflowRun> latest(int limit) {
        return transactions.inTransaction(() -> runs.latest(limit));
    }

    private WorkflowRun save(WorkflowRun run) {
        transactions.run(() -> runs.save(run));
        notifier.runRecorded(run);
        return run;
    }
}
