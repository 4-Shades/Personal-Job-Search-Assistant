package jobassistant.app.port;

import jobassistant.domain.workflow.WorkflowRun;

/** Tells the user about something that happened while they may be looking elsewhere (SRS-64). */
public interface Notifier {

    void runFailed(WorkflowRun run);

    /** A run was stored, when it started or when it ended. */
    default void runRecorded(WorkflowRun run) {
    }
}
