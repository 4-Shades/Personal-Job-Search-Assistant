package jobassistant.ui.jobs;

import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import jobassistant.app.jobs.IntakeOutcome;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.jobs.JobNotFoundException;
import jobassistant.app.jobs.ManageJobs;
import jobassistant.domain.UserEdit;
import jobassistant.domain.job.DuplicateFlag;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.Listing;

/**
 * The Jobs tab (SRS-1): the job list, pasting a job (SRS-13), and the review of possible
 * duplicates (SRS-19). A pasted duplicate is not saved; the existing job is selected instead (SRS-18).
 */
public final class JobsViewModel {

    private final ManageJobs manage;
    private final JobIntake intake;
    private final ZoneId zone;
    private final ObservableList<JobRow> rows = FXCollections.observableArrayList();
    private final ObjectProperty<JobRow> selected = new SimpleObjectProperty<>();
    private final BooleanProperty pasting = new SimpleBooleanProperty();
    private final StringProperty url = new SimpleStringProperty("");
    private final StringProperty description = new SimpleStringProperty("");
    private final StringProperty title = new SimpleStringProperty("");
    private final StringProperty company = new SimpleStringProperty("");
    private final StringProperty location = new SimpleStringProperty("");
    private final StringProperty deadline = new SimpleStringProperty("");
    private final StringProperty message = new SimpleStringProperty("");
    private final BooleanBinding canResolve = Bindings.createBooleanBinding(
            () -> selected.get() != null && selected.get().firstFlag().isPresent(), selected);
    private final StringBinding selectedFlag = Bindings.createStringBinding(
            () -> selected.get() == null ? "" : selected.get().flag(), selected);

    /** @param zone the user's time zone, for the date found */
    public JobsViewModel(ManageJobs manage, JobIntake intake, ZoneId zone) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.intake = Objects.requireNonNull(intake, "intake");
        this.zone = Objects.requireNonNull(zone, "zone");
    }

    public void load() {
        refresh(null);
    }

    public ObservableList<JobRow> rows() {
        return rows;
    }

    public ObjectProperty<JobRow> selected() {
        return selected;
    }

    /** Whether the paste form is shown. */
    public BooleanProperty pasting() {
        return pasting;
    }

    public StringProperty url() {
        return url;
    }

    public StringProperty description() {
        return description;
    }

    public StringProperty title() {
        return title;
    }

    public StringProperty company() {
        return company;
    }

    public StringProperty location() {
        return location;
    }

    /** YYYY-MM-DD, or empty for not stated. */
    public StringProperty deadline() {
        return deadline;
    }

    public StringProperty message() {
        return message;
    }

    /** True when the selected job is flagged, so "Not a duplicate" and "Merge" apply. */
    public BooleanBinding canResolve() {
        return canResolve;
    }

    /** The selected job's flag, or empty. */
    public StringBinding selectedFlag() {
        return selectedFlag;
    }

    public void startPaste() {
        pasting.set(true);
        message.set("");
    }

    public void cancelPaste() {
        clearForm();
        pasting.set(false);
    }

    public void savePasted() {
        IntakeOutcome outcome = intake.accept(Listing.pasted(url.get(), description.get(), title.get(),
                company.get(), location.get(), deadline.get()));
        switch (outcome) {
            case IntakeOutcome.Saved saved -> {
                clearForm();
                pasting.set(false);
                refresh(saved.job().id());
                message.set(saved.possibleDuplicateOf().isEmpty() ? "Job saved."
                        : "Job saved. It may be a duplicate of " + JobRow.label(saved.possibleDuplicateOf().getFirst(),
                                zone) + ". Choose \"Not a duplicate\" or \"Merge\" below.");
            }
            case IntakeOutcome.Duplicate duplicate -> {
                refresh(duplicate.existing().id());
                message.set("This job is already saved: " + JobRow.label(duplicate.existing(), zone)
                        + ". No new job was created.");
            }
            case IntakeOutcome.Rejected rejected -> message.set(rejected.reason());
        }
    }

    /** The selected job and the job it was flagged against are different jobs. */
    public void notDuplicate() {
        JobRow row = selected.get();
        if (row == null || row.firstFlag().isEmpty()) {
            return;
        }
        DuplicateFlag flag = row.firstFlag().get();
        attempt(() -> {
            manage.notDuplicate(flag.job().id(), flag.of().id(), UserEdit.fromUserAction());
            refresh(flag.job().id());
            message.set("Kept both jobs.");
        });
    }

    /** The selected job is the same as the earlier job it was flagged against: merge it into that job. */
    public void merge() {
        JobRow row = selected.get();
        if (row == null || row.firstFlag().isEmpty()) {
            return;
        }
        DuplicateFlag flag = row.firstFlag().get();
        attempt(() -> {
            Job kept = manage.merge(flag.job().id(), flag.of().id(), UserEdit.fromUserAction());
            refresh(kept.id());
            message.set("Merged into " + JobRow.label(kept, zone) + ".");
        });
    }

    private void attempt(Runnable change) {
        try {
            change.run();
        } catch (IllegalArgumentException | JobNotFoundException e) {
            refresh(null);
            message.set(e.getMessage());
        }
    }

    private void clearForm() {
        for (StringProperty field : List.of(url, description, title, company, location, deadline)) {
            field.set("");
        }
    }

    private void refresh(JobId select) {
        var flagsByJob = manage.flags().stream()
                .collect(Collectors.groupingBy(flag -> flag.job().id()));
        rows.setAll(manage.all().stream()
                .map(job -> new JobRow(job, flagsByJob.getOrDefault(job.id(), List.of()), zone))
                .toList());
        Predicate<JobRow> wanted = row -> row.job().id().equals(select);
        selected.set(select == null ? null : rows.stream().filter(wanted).findFirst().orElse(null));
    }
}
