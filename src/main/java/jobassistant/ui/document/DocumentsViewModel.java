package jobassistant.ui.document;

import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import jobassistant.app.document.ExportDocument;
import jobassistant.app.document.GenerateDocuments.Step;
import jobassistant.app.document.GenerationOutcome;
import jobassistant.app.document.ManageDocuments;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.job.JobId;
import jobassistant.ui.Async;
import jobassistant.ui.jobs.JobRow;

/**
 * The Documents tab: generates a resume and cover letter for the job selected in the Jobs tab in the
 * background (SRS-34, SRS-35, SRS-70), lists the saved versions (SRS-44) and opens the selected one
 * for {@link ReviewViewModel review}.
 */
public final class DocumentsViewModel {

    private final BiFunction<JobId, Consumer<Step>, GenerationOutcome> generate;
    private final ManageDocuments manage;
    private final ObservableValue<JobRow> job;
    private final Executor background;
    private final Executor fx;
    private final ZoneId zone;
    private final ReadOnlyStringWrapper jobText = new ReadOnlyStringWrapper("");
    private final ObservableList<VersionRow> versions = FXCollections.observableArrayList();
    private final ObjectProperty<VersionRow> selected = new SimpleObjectProperty<>();
    private final ReviewViewModel review;
    private final ReadOnlyBooleanWrapper generating = new ReadOnlyBooleanWrapper();
    private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper("");
    private final BooleanBinding canGenerate;
    private JobId shownJob;

    /**
     * @param job        the job selected in the Jobs tab, or null
     * @param background runs the model, one call at a time
     * @param files      writes exported files
     */
    public DocumentsViewModel(BiFunction<JobId, Consumer<Step>, GenerationOutcome> generate, ManageDocuments manage,
            ExportDocument exporter,
            ObservableValue<JobRow> job, Executor background, Executor files, Executor fx, ZoneId zone) {
        this.generate = Objects.requireNonNull(generate, "generate");
        this.manage = Objects.requireNonNull(manage, "manage");
        this.job = Objects.requireNonNull(job, "job");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.zone = Objects.requireNonNull(zone, "zone");
        this.review = new ReviewViewModel(manage, exporter, saved -> showVersions(saved.id()), files, fx);
        this.canGenerate = Bindings.createBooleanBinding(() -> job.getValue() != null && !generating.get(), job,
                generating);
        job.addListener((observable, old, row) -> showJob(row));
        selected.addListener((observable, old, row) -> showVersion(row));
        showJob(job.getValue());
    }

    /** Which job the documents are for. */
    public ReadOnlyStringProperty jobText() {
        return jobText.getReadOnlyProperty();
    }

    /** The job's saved versions, newest first. */
    public ObservableList<VersionRow> versions() {
        return versions;
    }

    public ObjectProperty<VersionRow> selected() {
        return selected;
    }

    /** The review of the selected version. */
    public ReviewViewModel review() {
        return review;
    }

    public ReadOnlyBooleanProperty generating() {
        return generating.getReadOnlyProperty();
    }

    /** The progress of the running generation, or how the last one ended. */
    public ReadOnlyStringProperty message() {
        return message.getReadOnlyProperty();
    }

    public BooleanBinding canGenerate() {
        return canGenerate;
    }

    /** Drafts both documents in the background. The rest of the application stays usable (SRS-71). */
    public void generate() {
        if (!canGenerate.get()) {
            return;
        }
        JobRow row = job.getValue();
        JobId id = row.job().id();
        generating.set(true);
        message.set("Waiting for the model...");
        Async.run(background, fx,
                () -> generate.apply(id, step -> fx.execute(() -> message.set(describe(step, name(row))))),
                outcome -> {
                    generating.set(false);
                    message.set(describe(outcome));
                    if (outcome instanceof GenerationOutcome.Generated generated && id.equals(shownJob)) {
                        showVersions(generated.resume().id());
                    }
                }, failure -> {
                    generating.set(false);
                    message.set("The documents could not be generated. Nothing was saved.");
                });
    }

    /** Checks the shown version again, after evidence or the profile changed. */
    public void refresh() {
        review.refresh();
    }

    /** Lists the versions again, after a run may have added some. The shown one stays. */
    public void reload() {
        if (shownJob != null && manage.versions(shownJob).size() != versions.size()) {
            showVersions(selected.get() == null ? null : selected.get().version().id());
        }
    }

    /** Saves changes the user made but did not save, before the vault is locked. */
    public void close() {
        review.saveAll();
    }

    private void showJob(JobRow row) {
        jobText.set(row == null ? "Select a job in the Jobs tab first." : name(row));
        JobId id = row == null ? null : row.job().id();
        // Scoring replaces the row of the same job; its documents stay as they are.
        if (!Objects.equals(id, shownJob)) {
            shownJob = id;
            showVersions(null);
        }
    }

    private static String name(JobRow row) {
        return row.job().title().orElse("Untitled job") + row.job().company().map(name -> " at " + name).orElse("");
    }

    private void showVersions(DocumentVersionId select) {
        List<DocumentVersion> saved = shownJob == null ? List.of() : manage.versions(shownJob).reversed();
        versions.setAll(saved.stream().map(version -> VersionRow.of(version, zone)).toList());
        selected.set(versions.stream().filter(row -> row.version().id().equals(select)).findFirst()
                .orElse(versions.isEmpty() ? null : versions.getFirst()));
    }

    private void showVersion(VersionRow row) {
        review.show(row == null ? null : row.version(), job.getValue() == null ? "" : name(job.getValue()));
    }

    private static String describe(Step step, String job) {
        return switch (step) {
            case CHOOSING_EVIDENCE -> "Choosing evidence for " + job + "...";
            case WRITING_RESUME -> "Step 1 of 2: writing the resume for " + job
                    + ". This can take a few minutes while the model loads.";
            case WRITING_LETTER -> "Step 2 of 2: writing the cover letter for " + job + "...";
        };
    }

    private static String describe(GenerationOutcome outcome) {
        return switch (outcome) {
            case GenerationOutcome.Generated generated -> (generated.letter().isPresent()
                    ? "Saved a resume and a cover letter."
                    : "Saved a resume. No cover letter: the model gave no sentence your evidence supports.")
                    + rejected(generated.rejectedBullets() + generated.rejectedLetter());
            case GenerationOutcome.NoEvidence none ->
                    "There is no Verified experience, project or skill. Add or confirm some in the knowledge base.";
            case GenerationOutcome.NotAnalyzed notAnalyzed -> "Analyze this job in the Jobs tab first, or add its requirements"
                    + " there.";
            case GenerationOutcome.LlmUnavailable unavailable -> unavailable.reason();
            case GenerationOutcome.JobGone gone -> "The job no longer exists, so nothing was saved.";
        };
    }

    private static String rejected(int count) {
        return count == 0 ? "" : " " + count + (count == 1 ? " sentence" : " sentences")
                + " from the model said more than your evidence and " + (count == 1 ? "was" : "were") + " not used.";
    }
}
