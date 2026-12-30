package jobassistant.testfixtures;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.port.WorkflowRuns;
import jobassistant.domain.workflow.RunId;
import jobassistant.domain.workflow.RunState;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;

/** Workflow runs kept in memory. */
public final class InMemoryWorkflowRuns implements WorkflowRuns {

    private final Map<RunId, WorkflowRun> runs = new LinkedHashMap<>();

    @Override
    public synchronized void save(WorkflowRun run) {
        runs.put(run.id(), run);
    }

    @Override
    public synchronized List<WorkflowRun> latest(int limit) {
        return List.copyOf(runs.values()).reversed().stream()
                .sorted(Comparator.comparing(WorkflowRun::startedAt).reversed()).limit(limit).toList();
    }

    @Override
    public synchronized List<WorkflowRun> unfinished() {
        return runs.values().stream().filter(run -> run.state() == RunState.RUNNING).toList();
    }

    @Override
    public synchronized Optional<Instant> lastStart(Workflow workflow) {
        return runs.values().stream().filter(run -> run.workflow() == workflow && run.job().isEmpty())
                .map(WorkflowRun::startedAt).max(Comparator.naturalOrder());
    }
}
