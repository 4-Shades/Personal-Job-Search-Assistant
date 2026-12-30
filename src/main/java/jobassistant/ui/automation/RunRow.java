package jobassistant.ui.automation;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import jobassistant.domain.workflow.WorkflowRun;

/** One line of the run log. */
public record RunRow(WorkflowRun run, String started, String workflow, String startedBy, String state) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT);

    public RunRow {
        Objects.requireNonNull(run, "run");
    }

    static RunRow of(WorkflowRun run, ZoneId zone) {
        return new RunRow(run, TIME.withZone(zone).format(run.startedAt()), run.workflow().label(),
                switch (run.startedBy()) {
                    case USER -> "You";
                    case SCHEDULE -> "Schedule";
                    case RETRY -> "Retry";
                }, switch (run.state()) {
                    case RUNNING -> "Running";
                    case SUCCEEDED -> "Succeeded";
                    case FAILED -> "Failed";
                });
    }

    public String message() {
        return run.message();
    }
}
