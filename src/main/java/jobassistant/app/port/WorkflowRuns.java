package jobassistant.app.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;

/** The log of workflow runs (SRS-64). Use inside {@link Transactions}. */
public interface WorkflowRuns {

    /** Adds the run, or replaces the stored one with the same id. */
    void save(WorkflowRun run);

    /** The latest runs, newest first. */
    List<WorkflowRun> latest(int limit);

    /** Runs without an end: the one going on, or one that was cut off. */
    List<WorkflowRun> unfinished();

    /** When the last run over everything started, whoever started it; runs for one job do not count. */
    Optional<Instant> lastStart(Workflow workflow);
}
