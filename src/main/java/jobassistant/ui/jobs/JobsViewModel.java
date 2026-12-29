package jobassistant.ui.jobs;

import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import jobassistant.app.analysis.AnalysisOutcome;
import jobassistant.app.analysis.AnalyzeJob;
import jobassistant.app.jobs.IntakeOutcome;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.jobs.JobNotFoundException;
import jobassistant.app.jobs.ManageJobs;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.domain.UserEdit;
import jobassistant.domain.job.DuplicateFlag;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.Listing;
import jobassistant.ui.Async;

/**
 * The Jobs tab (SRS-1): the job list, pasting a job (SRS-13), and the review of possible
 * duplicates (SRS-19), and analyzing the selected job in the background (SRS-21, SRS-70, SRS-71). A pasted duplicate is not saved; the existing job is selected instead (SRS-18).
 */
public final class JobsViewModel {

    private final ManageJobs manage;
    private final JobIntake intake;
    private final AnalyzeJob analyze;
    private final Executor background;
    private final MatchEvidence matching;
    private final Executor matchingExecutor;
    private final Executor fx;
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
    private final ReadOnlyBooleanWrapper analyzing = new ReadOnlyBooleanWrapper();
    private final ReadOnlyStringWrapper analysisMessage = new ReadOnlyStringWrapper("");
    private final ObservableList<String> details = FXCollections.observableArrayList();
    /** Counts the searches for evidence, so that only the latest one is shown. */
    private int latestSearch;
    private final BooleanBinding canAnalyze = selected.isNotNull().and(analyzing.not());
    private final BooleanBinding canResolve = Bindings.createBooleanBinding(
            () -> selected.get() != null && selected.get().firstFlag().isPresent(), selected);
    private final StringBinding selectedFlag = Bindings.createStringBinding(
            () -> selected.get() == null ? "" : selected.get().flag(), selected);

    /**
     * @param background       runs the analysis, which can take minutes
     * @param matchingExecutor runs the search for evidence, one at a time and in order
     * @param zone             the user's time zone, for the date found
     */
    public JobsViewModel(ManageJobs manage, JobIntake intake, AnalyzeJob analyze, Executor background,
            MatchEvidence matching, Executor matchingExecutor, Executor fx, ZoneId zone) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.intake = Objects.requireNonNull(intake, "intake");
        this.analyze = Objects.requireNonNull(analyze, "analyze");
        this.background = Objects.requireNonNull(background, "background");
        this.matching = Objects.requireNonNull(matching, "matching");
        this.matchingExecutor = Objects.requireNonNull(matchingExecutor, "matchingExecutor");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.zone = Objects.requireNonNull(zone, "zone");
        selected.addListener((observable, old, row) -> refreshMatches());
    }

    public void load() {
        refresh(null);
    }

    /** Shows the stored jobs again after background work, keeping the user's selection. */
    public void reload() {
        refresh(selected.get() == null ? null : selected.get().job().id());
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

    /** The selected job's requirements, each with its match strength and evidence once found (SRS-31). */
    public ObservableList<String> details() {
        return details;
    }

    /** Looks up the evidence for the selected job again, for example after the evidence changed (SRS-11). */
    public void refreshMatches() {
        int search = ++latestSearch;
        JobRow row = selected.get();
        details.setAll(row == null ? List.of() : row.details(List.of()));
        if (details.isEmpty()) {
            return;
        }
        Async.run(matchingExecutor, fx, () -> matching.match(row.job()), matches -> {
            if (search == latestSearch) {
                details.setAll(row.details(matches));
            }
        }, failure -> {
            if (search == latestSearch) {
                details.addFirst("Your evidence could not be checked. Select the job again to retry.");
            }
        });
    }

    /** Whether an analysis is running. */
    public ReadOnlyBooleanProperty analyzing() {
        return analyzing.getReadOnlyProperty();
    }

    /** The progress of the running analysis, or how the last one ended. */
    public ReadOnlyStringProperty analysisMessage() {
        return analysisMessage.getReadOnlyProperty();
    }

    /** True when a job is selected and no analysis is running. */
    public BooleanBinding canAnalyze() {
        return canAnalyze;
    }

    /** Reads the selected job's requirements in the background. The tab stays usable meanwhile. */
    public void analyze() {
        if (!canAnalyze.get()) {
            return;
        }
        Job job = selected.get().job();
        String label = JobRow.label(job, zone);
        analyzing.set(true);
        analysisMessage.set("Analyzing " + label + "...");
        Async.run(background, fx,
                () -> analyze.analyze(job.id(), attempt -> fx.execute(() -> showAttempt(label, attempt))),
                outcome -> finishAnalysis(describe(outcome)),
                failure -> finishAnalysis("The analysis failed. The job was not changed."));
    }

    private void showAttempt(String label, int attempt) {
        analysisMessage.set("Analyzing " + label + ": attempt " + attempt + " of " + AnalyzeJob.MAX_ATTEMPTS
                + ". The first analysis can take over a minute while the model loads.");
    }

    private void finishAnalysis(String result) {
        analyzing.set(false);
        analysisMessage.set(result);
        reload();
    }

    private String describe(AnalysisOutcome outcome) {
        return switch (outcome) {
            case AnalysisOutcome.Analyzed analyzed -> {
                int count = analyzed.job().requirements().size();
                yield "Analyzed " + JobRow.label(analyzed.job(), zone) + ": " + count
                        + (count == 1 ? " requirement." : " requirements.")
                        + (analyzed.wholeDescription() ? ""
                                : " The description is very long, so only its beginning was read.")
                        + (analyzed.instructionsLeftOut() ? " Text that looks like instructions to an AI was left out."
                                + " Check the description." : "");
            }
            case AnalysisOutcome.NeedsReview review -> "The model gave no usable answer in " + AnalyzeJob.MAX_ATTEMPTS
                    + " attempts. The job is flagged for manual review and no requirements were saved.";
            case AnalysisOutcome.LlmUnavailable unavailable -> unavailable.reason();
            case AnalysisOutcome.JobGone gone -> "The job no longer exists, so nothing was saved.";
        };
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
