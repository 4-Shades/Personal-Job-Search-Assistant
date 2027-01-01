package jobassistant.ui.application;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import jobassistant.app.application.AlreadySubmittedException;
import jobassistant.app.application.ApplicationEntry;
import jobassistant.app.application.ApplyManually;
import jobassistant.app.application.ApprovalOutcome;
import jobassistant.app.application.ManageApplications;
import jobassistant.app.application.NoResumeException;
import jobassistant.app.document.ExportDocument;
import jobassistant.app.jobs.JobNotFoundException;
import jobassistant.app.port.PageNotOpenedException;
import jobassistant.domain.UserApproval;
import jobassistant.domain.application.ApplicationStatus;
import jobassistant.domain.application.EarlierApplication;
import jobassistant.domain.application.NotApprovedException;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.PackagedDocument;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.UnsupportedClaimsException;
import jobassistant.ui.Async;
import jobassistant.ui.document.FileNames;
import jobassistant.ui.document.VersionRow;
import jobassistant.ui.jobs.JobRow;

/**
 * The Applications tab: prepares an application for the job selected in the Jobs tab, shows exactly
 * what it sends, and takes the user's approval (SRS-45 to SRS-47, SRS-51). An approved application
 * is sent by the user on the employer's page and then marked as applied (SRS-48, SRS-50).
 */
public final class ApplicationsViewModel {

    private final ManageApplications manage;
    private final ApplyManually apply;
    private final ObservableValue<JobRow> job;
    private final Executor background;
    private final Executor fx;
    private final ZoneId zone;
    private final ReadOnlyStringWrapper jobText = new ReadOnlyStringWrapper("");
    private final ObservableList<ApplicationRow> applications = FXCollections.observableArrayList();
    private final ObjectProperty<ApplicationRow> selected = new SimpleObjectProperty<>();
    private final ReadOnlyStringWrapper statusText = new ReadOnlyStringWrapper("");
    private final ReadOnlyStringWrapper documentsText = new ReadOnlyStringWrapper("");
    private final ReadOnlyStringWrapper pageText = new ReadOnlyStringWrapper("");
    private final ObservableList<VersionRow> versions = FXCollections.observableArrayList();
    private final ObjectProperty<VersionRow> versionToUse = new SimpleObjectProperty<>();
    private final ObservableList<FieldRow> fields = FXCollections.observableArrayList();
    private final StringProperty fieldName = new SimpleStringProperty("");
    private final StringProperty fieldValue = new SimpleStringProperty("");
    private final ReadOnlyStringWrapper warning = new ReadOnlyStringWrapper("");
    private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper("");
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final BooleanBinding canPrepare;
    private final BooleanBinding canEdit = when(ApplicationStatus.PREPARING, ApplicationStatus.READY);
    private final BooleanBinding canApply = when(ApplicationStatus.READY);
    private final BooleanBinding canApprove;
    private final BooleanBinding canOpenPage;
    private List<EarlierApplication> warned = List.of();
    private ApplicationRow shown;
    private boolean loading;

    /**
     * @param job        the job selected in the Jobs tab, or null
     * @param background writes documents and files, and starts the browser
     */
    public ApplicationsViewModel(ManageApplications manage, ApplyManually apply, ObservableValue<JobRow> job,
            Executor background, Executor fx, ZoneId zone) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.apply = Objects.requireNonNull(apply, "apply");
        this.job = Objects.requireNonNull(job, "job");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.zone = Objects.requireNonNull(zone, "zone");
        this.canPrepare = Bindings.createBooleanBinding(() -> job.getValue() != null && !busy.get(), job, busy);
        this.canApprove = when(ApplicationStatus.PREPARING).and(warning.isEmpty());
        this.canOpenPage = canApply.and(Bindings.createBooleanBinding(() -> selected.get() != null
                && selected.get().content().destination().isPresent(), selected));
        job.addListener((observable, old, row) -> showJob(row));
        selected.addListener((observable, old, row) -> {
            // While the list is replaced, the table passes through selections nobody made.
            if (!loading) {
                show(row);
            }
        });
        showJob(job.getValue());
        show(null);
    }

    private BooleanBinding when(ApplicationStatus... statuses) {
        return Bindings.createBooleanBinding(() -> selected.get() != null && !busy.get()
                && List.of(statuses).contains(selected.get().entry().status()), selected, busy);
    }

    /** Which job "Prepare application" is for. */
    public ReadOnlyStringProperty jobText() {
        return jobText.getReadOnlyProperty();
    }

    /** Every application, the last prepared first. */
    public ObservableList<ApplicationRow> applications() {
        return applications;
    }

    public ObjectProperty<ApplicationRow> selected() {
        return selected;
    }

    /** Whether the selected application is approved or sent, and since when. */
    public ReadOnlyStringProperty statusText() {
        return statusText.getReadOnlyProperty();
    }

    /** The document versions in the package. */
    public ReadOnlyStringProperty documentsText() {
        return documentsText.getReadOnlyProperty();
    }

    /** Where the user applies. */
    public ReadOnlyStringProperty pageText() {
        return pageText.getReadOnlyProperty();
    }

    /**
     * The job's saved documents, newest first. Putting one in the package again renews its contact
     * details.
     */
    public ObservableList<VersionRow> versions() {
        return versions;
    }

    public ObjectProperty<VersionRow> versionToUse() {
        return versionToUse;
    }

    /** The values for the application form, by name. */
    public ObservableList<FieldRow> fields() {
        return fields;
    }

    public StringProperty fieldName() {
        return fieldName;
    }

    public StringProperty fieldValue() {
        return fieldValue;
    }

    /** Set while the user has to decide about applying again for the same position (SRS-51). */
    public ReadOnlyStringProperty warning() {
        return warning.getReadOnlyProperty();
    }

    /** How the last action ended. */
    public ReadOnlyStringProperty message() {
        return message.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty busy() {
        return busy.getReadOnlyProperty();
    }

    public BooleanBinding canPrepare() {
        return canPrepare;
    }

    public BooleanBinding canEdit() {
        return canEdit;
    }

    public BooleanBinding canApprove() {
        return canApprove;
    }

    public BooleanBinding canOpenPage() {
        return canOpenPage;
    }

    /** Whether the application is approved and not sent yet. */
    public BooleanBinding canApply() {
        return canApply;
    }

    /** Lists the applications again: jobs may have been merged and documents added elsewhere. */
    public void load() {
        load(shown == null ? null : shown.id());
    }

    private void load(PackageId select) {
        List<ApplicationRow> rows = manage.all().stream().map(entry -> new ApplicationRow(entry, zone)).toList();
        loading = true;
        try {
            applications.setAll(rows);
            selected.set(rows.stream().filter(row -> row.id().equals(select)).findFirst()
                    .orElse(rows.isEmpty() ? null : rows.getFirst()));
        } finally {
            loading = false;
        }
        show(selected.get());
    }

    /** Puts the newest documents and the contact details together for the selected job (SRS-45). */
    public void prepare() {
        if (!canPrepare.get()) {
            return;
        }
        JobRow row = job.getValue();
        message.set("Preparing the application for " + JobRow.nameOf(row.job()) + "...");
        inBackground(() -> manage.prepare(row.job().id()), prepared -> {
            load(prepared.entry().application().id());
            message.set(prepared.isNew() ? "Prepared. Review the documents and values, then approve."
                    : "This job already has an application that is not sent yet. It is shown below.");
        });
    }

    /** Shows the field in the form, to change or remove it. */
    public void choose(FieldRow field) {
        fieldName.set(field.name());
        fieldValue.set(field.value());
    }

    /** Adds the typed field, or changes the one with that name. */
    public void setField() {
        if (canEdit.get()) {
            String name = fieldName.get();
            attempt(() -> changed(manage.setField(shown.id(), name, fieldValue.get()), "Set \"" + name.strip() + "\"."));
        }
    }

    /** Removes the field named in the form. */
    public void removeField() {
        if (!canEdit.get()) {
            return;
        }
        String name = fieldName.get().strip();
        if (valueOf(name).isEmpty()) {
            message.set("Choose the field to remove.");
            return;
        }
        attempt(() -> {
            ApplicationEntry entry = manage.removeField(shown.id(), name);
            fieldName.set("");
            fieldValue.set("");
            changed(entry, "Removed \"" + name + "\".");
        });
    }

    /** Puts the chosen saved document in the package. */
    public void useDocument() {
        VersionRow version = versionToUse.get();
        if (!canEdit.get() || version == null) {
            return;
        }
        PackageId id = shown.id();
        inBackground(() -> manage.useDocument(id, version.version()),
                entry -> changed(entry, "The package now has: " + version.label() + "."));
    }

    private void changed(ApplicationEntry entry, String done) {
        boolean wasReady = shown != null && shown.entry().status() == ApplicationStatus.READY;
        load(entry.application().id());
        message.set(done + (wasReady && entry.status() == ApplicationStatus.PREPARING
                ? " The approval no longer counts. Approve the application again." : ""));
    }

    /**
     * The user approves the application as it is shown (SRS-46). Call only for the user's own action.
     * If they applied for the position before, this only shows the {@link #warning}.
     */
    public void approve() {
        if (canApprove.get()) {
            approve(List.of());
        }
    }

    /** The user has read the {@link #warning} and approves all the same (SRS-51). */
    public void approveAnyway() {
        if (!warning.get().isEmpty()) {
            approve(warned);
        }
    }

    /** The user does not approve after the {@link #warning}. */
    public void cancelApproval() {
        clearWarning();
        message.set("Not approved.");
    }

    private void approve(List<EarlierApplication> acknowledged) {
        if (hasUnsetValue()) {
            message.set("You typed a value that is not in the application. Choose \"Set value\" or clear it first.");
            return;
        }
        attempt(() -> {
            switch (manage.approve(shown.content(), UserApproval.fromUserAction(), acknowledged)) {
                case ApprovalOutcome.Approved approved -> {
                    load(approved.entry().application().id());
                    message.set("Approved as shown. Nothing was sent: apply on the employer's page, then mark it as"
                            + " applied.");
                }
                case ApprovalOutcome.AppliedBefore before -> {
                    warned = before.earlier();
                    warning.set("You already applied for this position: " + warned.stream().map(this::describe)
                            .collect(Collectors.joining("; ")) + ". Do you want to approve another application?");
                    message.set("");
                }
            }
        });
    }

    private String describe(EarlierApplication earlier) {
        String position = earlier.position().isEmpty() ? "Untitled job" : earlier.position();
        return position + (earlier.company().isEmpty() ? "" : " at " + earlier.company()) + " on "
                + ApplicationRow.time(earlier.appliedAt(), zone);
    }

    /** Opens the job's page in the browser, where the user applies (SRS-48). */
    public void openPage() {
        if (canOpenPage.get()) {
            PackageId id = shown.id();
            inBackground(() -> apply.openPage(id), page -> message.set("Opened " + page.getHost()
                    + " in your browser. Once you have sent the application there, mark it as applied."));
        }
    }

    /** The user says they have sent the application (SRS-50). */
    public void markApplied() {
        if (canApply.get()) {
            attempt(() -> {
                apply.markApplied(shown.id());
                load();
                message.set("Recorded as applied, with these documents and values.");
            });
        }
    }

    /** A file name for the document in the package, or empty if it has none of this kind. */
    public Optional<String> suggestedName(DocumentKind kind) {
        return document(kind).map(document -> FileNames.of(kind, JobRow.nameOf(shown.entry().job())));
    }

    /** Writes the document exactly as it is in the package, to upload it on the employer's page. */
    public void saveDocument(DocumentKind kind, Path target) {
        document(kind).ifPresent(document -> inBackground(() -> {
            ExportDocument.write(document.content(), target);
            return target;
        }, saved -> message.set("Saved to " + saved + ".")));
    }

    private Optional<PackagedDocument> document(DocumentKind kind) {
        return shown == null ? Optional.empty()
                : shown.content().documents().stream().filter(document -> document.kind() == kind).findFirst();
    }

    /** Whether the form holds something the user could believe is in the application. */
    private boolean hasUnsetValue() {
        String value = fieldValue.get().strip();
        return !value.isEmpty() && !valueOf(fieldName.get().strip()).equals(Optional.of(value));
    }

    private Optional<String> valueOf(String field) {
        return fields.stream().filter(row -> row.name().equals(field)).map(FieldRow::value).findFirst();
    }

    private void showJob(JobRow row) {
        jobText.set(row == null ? "Select a job in the Jobs tab first." : JobRow.nameOf(row.job()));
    }

    private void show(ApplicationRow row) {
        boolean same = shown != null && row != null && shown.id().equals(row.id());
        if (!same) {
            fieldName.set("");
            fieldValue.set("");
            message.set("");
        }
        if (!same || !shown.content().hash().equals(row.content().hash()) || row.entry().approval().isPresent()) {
            clearWarning();
        }
        shown = row;
        versionToUse.set(null);
        if (row == null) {
            statusText.set("");
            documentsText.set("");
            pageText.set("");
            fields.clear();
            versions.clear();
            return;
        }
        statusText.set(status(row));
        List<DocumentVersion> saved = manage.documentsFor(row.content().job());
        documentsText.set(row.content().documents().stream().map(document -> describe(document, saved))
                .collect(Collectors.joining("; ")) + (document(DocumentKind.COVER_LETTER).isPresent() ? ""
                        : "; no cover letter"));
        pageText.set(row.content().destination().map(page -> "Application page: " + page)
                .orElse("The job states no page to apply on. Apply the way it asks, then mark the application as"
                        + " applied."));
        fields.setAll(row.content().fields().entrySet().stream()
                .map(field -> new FieldRow(field.getKey(), field.getValue())).toList());
        versions.setAll(saved.reversed().stream().map(version -> VersionRow.of(version, zone)).toList());
    }

    private String status(ApplicationRow row) {
        return switch (row.entry().status()) {
            case PREPARING -> "Preparing: not approved as it is now";
            case READY -> "Ready: approved on "
                    + ApplicationRow.time(row.entry().approval().orElseThrow().approvedAt(), zone);
            case APPLIED -> "Applied on " + row.date();
        };
    }

    private static String describe(PackagedDocument document, List<DocumentVersion> saved) {
        return document.kind().label() + saved.stream().filter(version -> version.id().equals(document.version()))
                .findFirst().map(version -> ", version " + version.number()).orElse("");
    }

    private void clearWarning() {
        warned = List.of();
        warning.set("");
    }

    private void attempt(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            message.set(reason(e));
        }
    }

    private <T> void inBackground(Supplier<T> work, Consumer<T> done) {
        busy.set(true);
        Async.run(background, fx, work, result -> {
            busy.set(false);
            done.accept(result);
        }, failure -> {
            busy.set(false);
            message.set(reason(failure));
        });
    }

    private static String reason(RuntimeException failure) {
        return switch (failure) {
            case UnsupportedClaimsException unsupported ->
                    "The documents cannot be sent as they are. " + unsupported.getMessage()
                            + "\nCorrect them in the Documents tab, then put the new version in the package.";
            case NoResumeException expected -> expected.getMessage();
            case NotApprovedException expected -> expected.getMessage();
            case AlreadySubmittedException expected -> expected.getMessage();
            case PageNotOpenedException expected -> expected.getMessage();
            case JobNotFoundException expected -> "The job no longer exists.";
            case IllegalArgumentException expected -> expected.getMessage();
            case IllegalStateException expected -> expected.getMessage();
            case UncheckedIOException unwritten -> "The file could not be written. If it is open in another program,"
                    + " close it there and try again.";
            default -> "That did not work. Nothing was changed.";
        };
    }
}
