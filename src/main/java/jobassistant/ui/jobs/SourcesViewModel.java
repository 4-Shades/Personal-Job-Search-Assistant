package jobassistant.ui.jobs;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import jobassistant.app.discovery.DiscoveryRun;
import jobassistant.app.discovery.ManageSources;
import jobassistant.app.discovery.SourceReport;
import jobassistant.domain.UserEdit;
import jobassistant.domain.source.SourceKind;

/**
 * The job source list (SRS-14) and the manual "Run discovery now" action, which is recorded in the
 * run log. Discovery runs in the background, since it waits between requests (SRS-71, SRS-83).
 */
public final class SourcesViewModel {

    private final ManageSources manage;
    private final Supplier<DiscoveryRun> discover;
    private final ZoneId zone;
    private final Executor background;
    private final Executor fx;
    private final Runnable jobsChanged;
    private final ObservableList<SourceRow> sources = FXCollections.observableArrayList();
    private final ObjectProperty<SourceRow> selected = new SimpleObjectProperty<>();
    private final StringProperty name = new SimpleStringProperty("");
    private final ObjectProperty<SourceKind> kind = new SimpleObjectProperty<>(SourceKind.RSS);
    private final StringProperty url = new SimpleStringProperty("");
    private final BooleanProperty permitted = new SimpleBooleanProperty();
    private final StringProperty interval = new SimpleStringProperty(defaultInterval());
    private final StringProperty message = new SimpleStringProperty("");
    private final ObservableList<String> log = FXCollections.observableArrayList();
    private final BooleanProperty running = new SimpleBooleanProperty();
    private final StringBinding permitLabel = Bindings.createStringBinding(
            () -> selected.get() != null && selected.get().entry().permitted() ? "Mark not permitted" : "Mark permitted",
            selected);

    /**
     * @param discover    runs discovery and records the run
     * @param jobsChanged called on the interface thread after a run, to reload the job list
     */
    public SourcesViewModel(ManageSources manage, Supplier<DiscoveryRun> discover, Executor background,
            Executor fx, ZoneId zone, Runnable jobsChanged) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.discover = Objects.requireNonNull(discover, "discover");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.zone = Objects.requireNonNull(zone, "zone");
        this.jobsChanged = Objects.requireNonNull(jobsChanged, "jobsChanged");
    }

    public void load() {
        refresh();
    }

    public ObservableList<SourceRow> sources() {
        return sources;
    }

    public ObjectProperty<SourceRow> selected() {
        return selected;
    }

    public StringProperty name() {
        return name;
    }

    public ObjectProperty<SourceKind> kind() {
        return kind;
    }

    public StringProperty url() {
        return url;
    }

    /** The user's own finding that the site's terms allow automated access. */
    public BooleanProperty permitted() {
        return permitted;
    }

    /** Whole seconds between requests. */
    public StringProperty interval() {
        return interval;
    }

    public StringProperty message() {
        return message;
    }

    /** The last run's log: a summary line, then one line per source. */
    public ObservableList<String> log() {
        return log;
    }

    public BooleanProperty running() {
        return running;
    }

    public StringBinding permitLabel() {
        return permitLabel;
    }

    public void add() {
        try {
            var added = manage.add(name.get(), kind.get(), url.get(), permitted.get(), interval.get(),
                    UserEdit.fromUserAction());
            name.set("");
            url.set("");
            permitted.set(false);
            interval.set(defaultInterval());
            refresh();
            message.set("Added " + added.name() + ".");
        } catch (IllegalArgumentException e) {
            message.set(e.getMessage());
        }
    }

    public void togglePermitted() {
        SourceRow row = selected.get();
        if (row == null) {
            return;
        }
        try {
            var changed = manage.setPermitted(row.entry().id(), !row.entry().permitted(), UserEdit.fromUserAction());
            refresh();
            selected.set(sources.stream().filter(r -> r.entry().id().equals(changed.id())).findFirst().orElse(null));
            message.set(changed.name() + (changed.permitted() ? " is permitted." : " is not permitted. It will not be fetched."));
        } catch (IllegalArgumentException e) {
            refresh();
            message.set(e.getMessage());
        }
    }

    public void remove() {
        SourceRow row = selected.get();
        if (row == null) {
            return;
        }
        manage.remove(row.entry().id());
        refresh();
        message.set("Removed " + row.entry().name() + ". Jobs found there are kept.");
    }

    public void runDiscovery() {
        if (running.get()) {
            return;
        }
        if (sources.isEmpty()) {
            refresh();
        }
        if (sources.isEmpty()) {
            message.set("Add a job source first.");
            return;
        }
        running.set(true);
        message.set("Discovery is running...");
        background.execute(() -> {
            try {
                DiscoveryRun run = discover.get();
                fx.execute(() -> finished(run));
            } catch (RuntimeException e) {
                fx.execute(() -> {
                    running.set(false);
                    message.set("Discovery stopped: " + e.getMessage());
                });
            }
        });
    }

    private void finished(DiscoveryRun run) {
        List<String> lines = new ArrayList<>();
        DateTimeFormatter when = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
                .withZone(zone);
        int saved = run.saved();
        lines.add("Run at " + when.format(run.startedAt()) + ": "
                + (saved == 0 ? "no new jobs" : saved + (saved == 1 ? " new job" : " new jobs")));
        for (SourceReport report : run.reports()) {
            lines.add(report.source() + ": " + report.message());
        }
        log.setAll(lines);
        running.set(false);
        message.set("");
        jobsChanged.run();
    }

    private void refresh() {
        sources.setAll(manage.all().stream().map(SourceRow::new).toList());
        if (selected.get() != null && !sources.contains(selected.get())) {
            selected.set(null);
        }
    }

    private static String defaultInterval() {
        return Long.toString(ManageSources.DEFAULT_INTERVAL.toSeconds());
    }
}
