package jobassistant.app.workflow;

import java.util.Objects;

/** How the work of a run ended, in words for the run log. */
record RunResult(boolean succeeded, String message) {

    RunResult {
        Objects.requireNonNull(message, "message");
    }

    static RunResult success(String message) {
        return new RunResult(true, message);
    }

    static RunResult failure(String error) {
        return new RunResult(false, error);
    }
}
