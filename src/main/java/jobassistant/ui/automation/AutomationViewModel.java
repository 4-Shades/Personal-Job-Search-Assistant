package jobassistant.ui.automation;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import jobassistant.app.port.Notifier;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.workflow.RunRecorder;
import jobassistant.app.workflow.Scheduler;
import jobassistant.app.workflow.Workflows;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;
import jobassistant.ui.Ticker;

/**
 * The schedules, the run log and the notice of a failed run (SRS-20, SRS-60, SRS-64). It looks for due
 * runs every {@link #PERIOD} while the vault is open.
 */
public final class AutomationViewModel implements Notifier {

    static final Duration PERIOD = Duration.ofSeconds(30);
    /** The most runs the log shows. */
    static final int SHOWN = 200;

    private final Scheduler scheduler;
    private final Workflows workflows;
    private final RunRecorder recorder;
    private final Supplier<List<SkipNotice>> skipNotices;
    private final SkipReport skips = new SkipReport(this::when);
    private final Ticker ticker;
    private final Executor executor;
    private final Executor fx;
    private final ZoneId zone;
    private final Consumer<Workflow> changed;
    private final List<ScheduleForm> schedules = Arrays.stream(Workflow.values()).map(ScheduleForm::new).toList();
    private final ObservableList<RunRow> runs = FXCollections.observableArrayList();
    private final ObjectProperty<RunRow> selected = new SimpleObjectProperty<>();
    private final BooleanBinding canRetry = Bindings.createBooleanBinding(
            () -> selected.get() != null && selected.get().run().hasFailed(), selected);
    private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper("");
    private final ReadOnlyStringWrapper notice = new ReadOnlyStringWrapper("");
    private final ReadOnlyStringWrapper skipped = new ReadOnlyStringWrapper("");
    private final AtomicBoolean checking = new AtomicBoolean();
    private volatile boolean closed;
    private Runnable stopTicker = () -> { };

    /**
     * @param skipNotices gives the notices of skipped headless runs, each once
     * @param executor runs the workflows, one after the other
     * @param changed  told on the interface thread when a run may have changed what that workflow saves
     */
    public AutomationViewModel(Scheduler scheduler, Workflows workflows, RunRecorder recorder,
            Supplier<List<SkipNotice>> skipNotices, Ticker ticker, Executor executor, Executor fx, ZoneId zone,
            Consumer<Workflow> changed) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.workflows = Objects.requireNonNull(workflows, "workflows");
        this.recorder = Objects.requireNonNull(recorder, "recorder");
        this.skipNotices = Objects.requireNonNull(skipNotices, "skipNotices");
        this.ticker = Objects.requireNonNull(ticker, "ticker");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.zone = Objects.requireNonNull(zone, "zone");
        this.changed = Objects.requireNonNull(changed, "changed");
    }

    /** Marks runs that were cut off, shows the log, and starts looking for due runs. */
    public void start() {
        recorder.endInterrupted();
        Map<Workflow, Schedule> stored = scheduler.schedules();
        schedules.forEach(form -> form.show(stored.get(form.workflow())));
        refresh();
        reportFailedWhileClosed();
        reportSkipped();
        stopTicker = ticker.start(PERIOD, () -> {
            reportSkipped();
            runDue();
        });
        runDue();
    }

    /** Stops looking for due runs. A run going on ends when it next needs the vault. */
    public void close() {
        closed = true;
        stopTicker.run();
    }

    /** One per workflow. */
    public List<ScheduleForm> schedules() {
        return schedules;
    }

    /** The latest runs, newest first. */
    public ObservableList<RunRow> runs() {
        return runs;
    }

    public ObjectProperty<RunRow> selected() {
        return selected;
    }

    public BooleanBinding canRetry() {
        return canRetry;
    }

    public ReadOnlyStringProperty message() {
        return message.getReadOnlyProperty();
    }

    /** The headless runs skipped since the vault was unlocked or while it was closed; empty if none. */
    public ReadOnlyStringProperty skipped() {
        return skipped.getReadOnlyProperty();
    }

    /** The last failed or skipped run, until the user dismisses it; empty when there is none. */
    public ReadOnlyStringProperty notice() {
        return notice.getReadOnlyProperty();
    }

    public void dismissNotice() {
        notice.set("");
    }

    /** Selects the run the notice is about, so it can be read in full and retried. */
    public void selectFailed() {
        runs.stream().filter(row -> row.run().hasFailed()).findFirst().ifPresent(selected::set);
    }

    /** Saves all schedules or, if one is wrong, none. */
    public void save() {
        Map<Workflow, Schedule> read = new EnumMap<>(Workflow.class);
        try {
            schedules.forEach(form -> read.put(form.workflow(), form.read()));
        } catch (IllegalArgumentException e) {
            message.set(e.getMessage());
            return;
        }
        scheduler.save(read);
        message.set("Schedules saved.");
        refresh();
        runDue();
    }

    public void runNow(Workflow workflow) {
        message.set(workflow.label() + ": started.");
        start(() -> workflows.run(workflow, StartedBy.USER));
    }

    /** Runs the selected failed run again. */
    public void retry() {
        if (canRetry.get()) {
            WorkflowRun failed = selected.get().run();
            message.set(failed.workflow().label() + ": started again.");
            start(() -> workflows.retry(failed));
        }
    }

    /** A headless run has no window to report in, so a workflow whose last run failed is reported here. */
    private void reportFailedWhileClosed() {
        Set<Workflow> seen = EnumSet.noneOf(Workflow.class);
        recorder.latest(SHOWN).stream().filter(run -> run.job().isEmpty() && seen.add(run.workflow()))
                .filter(run -> run.hasFailed() && run.startedBy() == StartedBy.SCHEDULE).findFirst()
                .ifPresent(this::runFailed);
    }

    private void reportSkipped() {
        List<SkipNotice> found = skipNotices.get();
        fx.execute(() -> {
            skips.add(found);
            skipped.set(skips.summary());
            if (notice.get().isEmpty()) {
                skips.next().ifPresent(notice::set);
            }
        });
    }

    /** Checks at most once at a time: ticks during a long run would only pile up. */
    private void runDue() {
        if (checking.compareAndSet(false, true)) {
            start(() -> {
                try {
                    scheduler.runDue();
                } finally {
                    checking.set(false);
                }
            });
        }
    }

    private void start(Runnable work) {
        executor.execute(() -> {
            if (closed) {
                return;
            }
            try {
                work.run();
            } catch (RuntimeException e) {
                // After closing this is expected, and the run is marked as interrupted at the next start.
                if (!closed) {
                    fx.execute(() -> notice.set("A run could not be recorded: " + e.getMessage()));
                }
            }
        });
    }

    @Override
    public void runRecorded(WorkflowRun run) {
        fx.execute(() -> {
            if (closed) {
                return;
            }
            refresh();
            // The Jobs and Documents tabs show the result of what was started there for one job.
            if (run.endedAt().isPresent() && !(run.startedBy() == StartedBy.USER && run.job().isPresent())) {
                changed.accept(run.workflow());
            }
        });
    }

    @Override
    public void runFailed(WorkflowRun run) {
        fx.execute(() -> notice.set(run.workflow().label() + " failed at " + when(run.startedAt()) + ". "
                + run.message()));
    }

    private void refresh() {
        WorkflowRun chosen = selected.get() == null ? null : selected.get().run();
        selected.set(null); // so that the table selects the row again, which it forgets with the old rows
        runs.setAll(recorder.latest(SHOWN).stream().map(run -> RunRow.of(run, zone)).toList());
        selected.set(chosen == null ? null : runs.stream().filter(row -> row.run().id().equals(chosen.id()))
                .findFirst().orElse(null));
        schedules.forEach(form -> form.showNext(scheduler.next(form.workflow())
                .map(next -> "Next run: " + when(next)).orElse("Off")));
    }

    private String when(Instant instant) {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT).withZone(zone).format(instant);
    }
}
