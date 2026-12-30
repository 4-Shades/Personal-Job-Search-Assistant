package jobassistant.ui.jobs;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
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
import jobassistant.app.matching.JobFilter;
import jobassistant.app.matching.ScoreJobs;
import jobassistant.domain.UserEdit;
import jobassistant.domain.job.DuplicateFlag;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.Listing;
import jobassistant.domain.match.JobScore;
import jobassistant.ui.Async;

/**
 * The Jobs tab (SRS-1): the job list ranked by score with its filters (SRS-33), pasting a job
 * (SRS-13), the review of possible duplicates (SRS-19), and analyzing the selected job in the
 * background (SRS-21, SRS-70, SRS-71). A pasted duplicate is not saved; the existing job is
 * selected instead (SRS-18). Jobs are listed at once and scored in the background.
 */
public final class JobsViewModel {

    private final ManageJobs manage;
    private final JobIntake intake;
    private final BiFunction<JobId, IntConsumer, AnalysisOutcome> analyze;
    private final Executor background;
    private final ScoreJobs scorer;
    private final Executor scoringExecutor;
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
    private final BooleanProperty replacePending = new SimpleBooleanProperty();
    private final ObservableList<DetailLine> details = FXCollections.observableArrayList();
    private final RequirementEditor editor;
    private final StringProperty minimumScore = new SimpleStringProperty("");
    private final StringProperty locationFilter = new SimpleStringProperty("");
    private final StringProperty deadlineBefore = new SimpleStringProperty("");
    private final ReadOnlyStringWrapper filterMessage = new ReadOnlyStringWrapper("");
    private final ReadOnlyBooleanWrapper scoring = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper scoringFailed = new ReadOnlyBooleanWrapper();
    private final ReadOnlyIntegerWrapper timesShown = new ReadOnlyIntegerWrapper();
    /** Counts the scorings, so that only the latest one is run and shown. */
    private final AtomicInteger latestScoring = new AtomicInteger();
    private List<Job> stored = List.of();
    private Map<JobId, List<DuplicateFlag>> flags = Map.of();
    private Map<JobId, JobScore> scores = Map.of();
    private boolean replacingRows;
    private final BooleanBinding canAnalyze = selected.isNotNull().and(analyzing.not());
    private final BooleanBinding canResolve = Bindings.createBooleanBinding(
            () -> selected.get() != null && selected.get().firstFlag().isPresent(), selected);
    private final StringBinding selectedFlag = Bindings.createStringBinding(
            () -> selected.get() == null ? "" : selected.get().flag(), selected);

    /**
     * @param background      runs the analysis, which can take minutes
     * @param scoringExecutor runs the scoring, one at a time and in order
     * @param zone            the user's time zone, for the date found
     */
    public JobsViewModel(ManageJobs manage, JobIntake intake,
            BiFunction<JobId, IntConsumer, AnalysisOutcome> analyze, Executor background,
            ScoreJobs scorer, Executor scoringExecutor, Executor fx, ZoneId zone) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.intake = Objects.requireNonNull(intake, "intake");
        this.analyze = Objects.requireNonNull(analyze, "analyze");
        this.background = Objects.requireNonNull(background, "background");
        this.scorer = Objects.requireNonNull(scorer, "scorer");
        this.scoringExecutor = Objects.requireNonNull(scoringExecutor, "scoringExecutor");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.zone = Objects.requireNonNull(zone, "zone");
        this.editor = new RequirementEditor(manage, this::refresh);
        selected.addListener((observable, old, row) -> showSelected(old, row));
        for (StringProperty filter : List.of(minimumScore, locationFilter, deadlineBefore)) {
            filter.addListener((observable, old, typed) -> showRows(selectedId()));
        }
    }

    public void load() {
        refresh(null);
    }

    /** Shows the stored jobs again after background work, keeping the user's selection. */
    public void reload() {
        refresh(selectedId());
    }

    public ObservableList<JobRow> rows() {
        return rows;
    }

    public ObjectProperty<JobRow> selected() {
        return selected;
    }

    /** The user selects a row in the table. Changes the table makes while its rows are replaced are ignored. */
    void select(JobRow row) {
        if (!replacingRows) {
            selected.set(row);
        }
    }

    /** Changes each time the rows were replaced, after which the table selects {@link #selected} again. */
    ReadOnlyIntegerProperty timesShown() {
        return timesShown.getReadOnlyProperty();
    }

    /** Corrects the selected job's requirements (SRS-24). */
    public RequirementEditor editor() {
        return editor;
    }

    /** Only jobs with at least this score, or empty for all (SRS-33). */
    public StringProperty minimumScore() {
        return minimumScore;
    }

    /** Only jobs whose location contains this text, or empty for all. */
    public StringProperty locationFilter() {
        return locationFilter;
    }

    /** Only jobs with a deadline before this day, YYYY-MM-DD, or empty for all. */
    public StringProperty deadlineBefore() {
        return deadlineBefore;
    }

    /** How many jobs the filters leave, or which filter cannot be read. */
    public ReadOnlyStringProperty filterMessage() {
        return filterMessage.getReadOnlyProperty();
    }

    public void clearFilters() {
        minimumScore.set("");
        locationFilter.set("");
        deadlineBefore.set("");
    }

    /** Whether scores are being calculated (SRS-70). */
    public ReadOnlyBooleanProperty scoring() {
        return scoring.getReadOnlyProperty();
    }

    /** Whether the last scoring failed, so {@link #rescore} is offered. */
    public ReadOnlyBooleanProperty scoringFailed() {
        return scoringFailed.getReadOnlyProperty();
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

    /** Why the selected job has its score: factors, requirements and evidence (SRS-31, SRS-69). */
    public ObservableList<DetailLine> details() {
        return details;
    }

    /**
     * Scores every analyzed job again, for example after the evidence, profile or weights changed
     * (SRS-11, SRS-29). The scores known so far stay until the new ones are ready.
     */
    public void rescore() {
        int run = latestScoring.incrementAndGet();
        scoring.set(true);
        scoringFailed.set(false);
        Async.run(scoringExecutor, fx,
                () -> run == latestScoring.get() ? scorer.scoreAll() : List.<JobScore>of(), scored -> {
                    if (run == latestScoring.get()) {
                        scoring.set(false);
                        scores = scored.stream().collect(Collectors.toMap(score -> score.job().id(),
                                Function.identity()));
                        showRows(selectedId());
                    }
                }, failure -> {
                    if (run == latestScoring.get()) {
                        scoring.set(false);
                        scoringFailed.set(true);
                    }
                });
    }

    private void showSelected(JobRow old, JobRow row) {
        if (old == null || row == null || !old.job().id().equals(row.job().id())) {
            replacePending.set(false);
        }
        details.setAll(row == null ? List.of() : MatchDetails.of(row.job(), row.match()));
        editor.show(row == null ? null : row.job());
    }

    private JobId selectedId() {
        return selected.get() == null ? null : selected.get().job().id();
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

    /**
     * Reads the selected job's requirements in the background. The tab stays usable meanwhile. A job
     * that has requirements asks first, because corrections would be replaced too (SRS-24).
     */
    public void analyze() {
        if (!canAnalyze.get()) {
            return;
        }
        if (selected.get().job().requirements().isEmpty()) {
            startAnalysis();
        } else {
            replacePending.set(true);
        }
    }

    /** Whether the user is asked if analyzing again may replace the requirements. */
    public BooleanProperty replacePending() {
        return replacePending;
    }

    public void confirmReplace() {
        if (replacePending.get() && canAnalyze.get()) {
            replacePending.set(false);
            startAnalysis();
        }
    }

    public void cancelReplace() {
        replacePending.set(false);
    }

    private void startAnalysis() {
        Job job = selected.get().job();
        String label = JobRow.label(job, zone);
        analyzing.set(true);
        analysisMessage.set("Analyzing " + label + "...");
        Async.run(background, fx,
                () -> analyze.apply(job.id(), attempt -> fx.execute(() -> showAttempt(label, attempt))),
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
                message.set(saved.possibleDuplicateOf().isEmpty()
                        ? "Job saved." + (selected.get() == null ? " Your filters hide it." : "")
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

    /** Reads the jobs again, lists them at once and scores them in the background. */
    private void refresh(JobId select) {
        stored = manage.all();
        flags = manage.flags().stream().collect(Collectors.groupingBy(flag -> flag.job().id()));
        showRows(select);
        rescore();
    }

    /** Lists the jobs the filters leave, highest score first and those without a score last, as found (SRS-33). */
    private void showRows(JobId select) {
        JobFilter filter = readFilters();
        List<JobRow> shown = stored.stream()
                .map(job -> new JobRow(job, flags.getOrDefault(job.id(), List.of()), zone, scoreOf(job)))
                .filter(row -> filter.accepts(row.job(), row.points()))
                .sorted(Comparator.comparingDouble((JobRow row) -> row.points().orElse(-1)).reversed())
                .toList();
        replacingRows = true;
        try {
            rows.setAll(shown);
        } finally {
            replacingRows = false;
        }
        if (filterMessage.get().isEmpty() && !filter.equals(JobFilter.none())) {
            filterMessage.set("Showing " + shown.size() + " of " + stored.size() + " jobs.");
        }
        selected.set(shown.stream().filter(row -> row.job().id().equals(select)).findFirst().orElse(null));
        timesShown.set(timesShown.get() + 1);
    }

    /** A score from before the job was changed is not its score any more. */
    private Optional<JobScore> scoreOf(Job job) {
        return Optional.ofNullable(scores.get(job.id())).filter(score -> score.job().equals(job));
    }

    /** What can be read of the filters; the message names the rest. */
    private JobFilter readFilters() {
        List<String> problems = new ArrayList<>();
        OptionalDouble minimum = OptionalDouble.empty();
        String typedScore = minimumScore.get().strip();
        if (typedScore.matches("\\d{1,3}(\\.\\d{0,3})?") && Double.parseDouble(typedScore) <= 100) {
            minimum = OptionalDouble.of(Double.parseDouble(typedScore));
        } else if (!typedScore.isEmpty()) {
            problems.add("The minimum score must be a number from 0 to 100.");
        }
        Optional<LocalDate> before = Optional.empty();
        String typedDate = deadlineBefore.get().strip();
        try {
            before = typedDate.isEmpty() ? Optional.empty() : Optional.of(LocalDate.parse(typedDate));
        } catch (DateTimeParseException e) {
            problems.add("The deadline must be a date such as 2027-01-31.");
        }
        filterMessage.set(String.join(" ", problems));
        return new JobFilter(minimum, locationFilter.get(), before);
    }
}
