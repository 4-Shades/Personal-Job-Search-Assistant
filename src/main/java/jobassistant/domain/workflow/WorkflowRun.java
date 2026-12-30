package jobassistant.domain.workflow;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.job.JobId;

/**
 * One run of a workflow (SRS-64).
 *
 * @param job     the one job it was for; empty for a run over everything that is waiting
 * @param endedAt empty while it is running
 * @param message what came of it, or the error of a failed run
 */
public record WorkflowRun(RunId id, Workflow workflow, StartedBy startedBy, Optional<JobId> job, RunState state,
        Instant startedAt, Optional<Instant> endedAt, String message) {

    public static final int MAX_MESSAGE = 2_000;

    public WorkflowRun {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(workflow, "workflow");
        Objects.requireNonNull(startedBy, "startedBy");
        Objects.requireNonNull(job, "job");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(endedAt, "endedAt");
        Objects.requireNonNull(message, "message");
        if ((state == RunState.RUNNING) == endedAt.isPresent()) {
            throw new IllegalArgumentException("A run has an end if and only if it is not running");
        }
        if (message.length() > MAX_MESSAGE) {
            message = message.substring(0, MAX_MESSAGE - 3) + "...";
        }
    }

    public static WorkflowRun start(Workflow workflow, StartedBy startedBy, Optional<JobId> job, Instant now) {
        return new WorkflowRun(RunId.random(), workflow, startedBy, job, RunState.RUNNING, now, Optional.empty(), "");
    }

    public WorkflowRun succeeded(Instant now, String result) {
        return end(RunState.SUCCEEDED, now, result);
    }

    public WorkflowRun failed(Instant now, String error) {
        return end(RunState.FAILED, now, error);
    }

    public boolean hasFailed() {
        return state == RunState.FAILED;
    }

    private WorkflowRun end(RunState how, Instant now, String text) {
        if (state != RunState.RUNNING) {
            throw new IllegalStateException("The run has ended already");
        }
        return new WorkflowRun(id, workflow, startedBy, job, how, startedAt, Optional.of(now), text);
    }
}
