package jobassistant.ui.document;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import jobassistant.app.document.ExportDocument;
import jobassistant.app.document.ManageDocuments;
import jobassistant.domain.document.Claim;
import jobassistant.domain.document.ClaimCheck;
import jobassistant.domain.document.ClaimId;
import jobassistant.domain.document.DocumentDraft;
import jobassistant.domain.document.DocumentOutline;
import jobassistant.domain.document.DocumentReview;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.document.UnsupportedClaimsException;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.ui.Async;

/**
 * The review of one document: each claim beside its evidence, editable (SRS-40), checked again after
 * each change (SRS-41), and exported only when every claim is supported (SRS-39, SRS-42).
 *
 * <p>Changes are kept in memory, for each version apart, until they are saved as a new version
 * (SRS-44). {@link #saveAll} saves what is left when the vault is locked, so no edit is lost.
 */
public final class ReviewViewModel {

    private record Unsaved(DocumentVersion version, DocumentDraft draft) {
    }

    private final ManageDocuments manage;
    private final ExportDocument exporter;
    private final Consumer<DocumentVersion> saved;
    private final Executor background;
    private final Executor fx;
    private final Map<DocumentVersionId, Unsaved> unsavedDrafts = new LinkedHashMap<>();
    private final ObservableList<ReviewLine> lines = FXCollections.observableArrayList();
    private final ObjectProperty<ReviewLine> selected = new SimpleObjectProperty<>();
    private final ReadOnlyIntegerWrapper timesShown = new ReadOnlyIntegerWrapper();
    private final StringProperty claimText = new SimpleStringProperty("");
    private final ObservableList<EvidenceRow> linked = FXCollections.observableArrayList();
    private final ObjectProperty<EvidenceRow> selectedLink = new SimpleObjectProperty<>();
    private final ObservableList<EvidenceRow> linkable = FXCollections.observableArrayList();
    private final ObjectProperty<EvidenceRow> toLink = new SimpleObjectProperty<>();
    private final ReadOnlyBooleanWrapper unsaved = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper exportable = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper profileNewer = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper exporting = new ReadOnlyBooleanWrapper();
    private final ReadOnlyStringWrapper checkText = new ReadOnlyStringWrapper("");
    private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper("");
    private final BooleanBinding canExport = exportable.and(unsaved.not()).and(exporting.not());
    private DocumentVersion version;
    private DocumentDraft draft;
    private String jobName = "";
    private boolean nameMissing;
    private boolean showing;

    /**
     * @param saved      told each version saved here
     * @param background writes the exported file
     */
    ReviewViewModel(ManageDocuments manage, ExportDocument exporter, Consumer<DocumentVersion> saved,
            Executor background, Executor fx) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.exporter = Objects.requireNonNull(exporter, "exporter");
        this.saved = Objects.requireNonNull(saved, "saved");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        claimText.addListener((observable, old, typed) -> showState());
    }

    /** The document's lines, each claim with its evidence and check. */
    public ObservableList<ReviewLine> lines() {
        return lines;
    }

    /** The line chosen in the table, or null. */
    public ObjectProperty<ReviewLine> selected() {
        return selected;
    }

    /** Changes each time the lines were replaced, after which the table selects {@link #selected} again. */
    ReadOnlyIntegerProperty timesShown() {
        return timesShown.getReadOnlyProperty();
    }

    /** The text of the selected claim, as the user edits it. */
    public StringProperty claimText() {
        return claimText;
    }

    /** The evidence the selected claim is linked to. */
    public ObservableList<EvidenceRow> linked() {
        return linked;
    }

    public ObjectProperty<EvidenceRow> selectedLink() {
        return selectedLink;
    }

    /** Verified evidence the selected claim is not linked to yet. */
    public ObservableList<EvidenceRow> linkable() {
        return linkable;
    }

    public ObjectProperty<EvidenceRow> toLink() {
        return toLink;
    }

    /** Whether the shown document has changes that are in no version yet. */
    public ReadOnlyBooleanProperty unsaved() {
        return unsaved.getReadOnlyProperty();
    }

    /** False while a claim is flagged, a change is not saved or a file is being written (SRS-39). */
    public BooleanBinding canExport() {
        return canExport;
    }

    /** Whether the profile holds other employers, education or certifications than this resume. */
    public ReadOnlyBooleanProperty profileNewer() {
        return profileNewer.getReadOnlyProperty();
    }

    /** Whether the document can be exported, and what stands in the way. */
    public ReadOnlyStringProperty checkText() {
        return checkText.getReadOnlyProperty();
    }

    /** How the last action ended. */
    public ReadOnlyStringProperty message() {
        return message.getReadOnlyProperty();
    }

    /** Shows a version, with the changes made to it earlier if they are not saved yet. */
    void show(DocumentVersion shown, String job) {
        applyTyped();
        version = shown;
        jobName = job;
        message.set("");
        if (version == null) {
            draft = null;
        } else {
            Unsaved earlier = unsavedDrafts.get(version.id());
            draft = earlier == null ? manage.open(version) : manage.recheck(version.job(), earlier.draft());
        }
        showDraft(null);
    }

    /** Checks the shown document again, after evidence or the profile changed. */
    void refresh() {
        if (version != null) {
            applyTyped();
            draft = manage.recheck(version.job(), draft);
            showDraft(selectedClaim().map(Claim::id).orElse(null));
        }
    }

    /** The user chooses a line. Changes the table makes while its lines are replaced are ignored. */
    public void select(ReviewLine line) {
        if (showing || line == selected.get()) {
            return;
        }
        if (applyTyped()) {
            // The lines were replaced, so the chosen one is a new object.
            select(lines.stream().filter(other -> line.claim().isPresent() ? other.claim().equals(line.claim())
                    : other.text().equals(line.text())).findFirst().orElse(null));
            return;
        }
        selected.set(line);
        showClaim();
    }

    /** Takes over the typed text and checks the claim again (SRS-41). */
    public void apply() {
        message.set("");
        applyTyped();
    }

    public void removeClaim() {
        selectedClaim().ifPresent(claim -> {
            message.set("Removed one claim.");
            keep(draft.remove(claim.id()), null);
        });
    }

    /** Links the selected claim to {@link #toLink}, too. */
    public void link() {
        EvidenceRow row = toLink.get();
        if (row != null) {
            changeLink(row, true);
        }
    }

    public void unlink() {
        EvidenceRow row = selectedLink.get();
        if (row != null) {
            changeLink(row, false);
        }
    }

    private void changeLink(EvidenceRow row, boolean link) {
        applyTyped();
        message.set("");
        selectedClaim().ifPresent(claim -> change(claim.withLink(row.id(), link)));
    }

    /** Replaces the copied employers, education and certifications with those in the profile now. */
    public void useCurrentProfile() {
        if (version != null) {
            applyTyped();
            keep(manage.useCurrentProfile(version.job(), draft), selectedClaim().map(Claim::id).orElse(null));
        }
    }

    /** Saves the changes as a new version. The version they started from stays as it was (SRS-44). */
    public void save() {
        applyTyped();
        if (version == null || !unsavedDrafts.containsKey(version.id())) {
            return;
        }
        Optional<DocumentVersion> next = manage.save(version.job(), draft.body());
        if (next.isEmpty()) {
            message.set("The job no longer exists, so nothing was saved.");
            return;
        }
        unsavedDrafts.remove(version.id());
        saved.accept(next.get());
        message.set("Saved as version " + next.get().number() + ".");
    }

    /** Saves every change left as new versions, before the vault is locked. */
    void saveAll() {
        applyTyped();
        List.copyOf(unsavedDrafts.values()).forEach(left -> manage.save(left.version().job(), left.draft().body()));
        unsavedDrafts.clear();
    }

    /** A file name such as "Resume - Backend Developer at Acme Corp.docx". */
    public String suggestedName() {
        if (version == null) {
            return "";
        }
        String name = (version.kind().label() + " - " + jobName).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").strip()
                .replaceAll("\\s+", " ");
        return (name.length() > 100 ? name.substring(0, 100).strip() : name) + ".docx";
    }

    /** Writes the shown version to the file. */
    public void export(Path target) {
        if (!canExport.get()) {
            return;
        }
        DocumentVersion exported = version;
        exporting.set(true);
        message.set("Exporting...");
        Async.run(background, fx, () -> {
            exporter.export(exported, target);
            return true;
        }, done -> {
            exporting.set(false);
            message.set("Exported to " + target + ".");
        }, failure -> {
            exporting.set(false);
            message.set(switch (failure) {
                case UnsupportedClaimsException unsupported -> unsupported.getMessage();
                case UncheckedIOException io -> "The file could not be written. If it is open in another program,"
                        + " close it there, or choose another place.";
                default -> "The document could not be exported.";
            });
        });
    }

    /** Takes over typed text that is not in the draft yet. Returns whether the lines were replaced. */
    private boolean applyTyped() {
        if (!isTyped()) {
            return false;
        }
        try {
            change(selectedClaim().orElseThrow().withText(claimText.get()));
            return true;
        } catch (IllegalArgumentException e) {
            String problem = e.getMessage() + ". The claim keeps its earlier text.";
            showClaim();
            message.set(problem);
            return false;
        }
    }

    private boolean isTyped() {
        return selectedClaim().filter(claim -> !claim.text().equals(claimText.get().strip())).isPresent();
    }

    private void change(Claim changed) {
        keep(manage.change(version.job(), draft, changed), changed.id());
    }

    private void keep(DocumentDraft changed, ClaimId select) {
        draft = changed;
        if (draft.body().equals(version.body())) {
            unsavedDrafts.remove(version.id());
        } else {
            unsavedDrafts.put(version.id(), new Unsaved(version, draft));
        }
        showDraft(select);
    }

    private Optional<Claim> selectedClaim() {
        if (draft == null || selected.get() == null) {
            return Optional.empty();
        }
        return selected.get().claim().flatMap(id ->
                draft.review().claims().stream().filter(claim -> claim.id().equals(id)).findFirst());
    }

    private void showDraft(ClaimId select) {
        List<ReviewLine> shown = new ArrayList<>();
        if (draft != null) {
            ContactDetails contact = manage.contact();
            nameMissing = contact.fullName().isEmpty();
            profileNewer.set(manage.isProfileNewer(draft));
            DocumentReview review = draft.review();
            Map<ClaimId, ClaimCheck> checks = review.checks().stream()
                    .collect(Collectors.toMap(check -> check.claim().id(), Function.identity()));
            for (DocumentOutline.Line line : DocumentOutline.of(draft.body(), contact)) {
                shown.add(line.claim().map(checks::get)
                        .map(check -> ReviewLine.claim(line, check, review.evidence(check.claim())))
                        .orElseGet(() -> ReviewLine.other(line)));
            }
        }
        showing = true;
        try {
            lines.setAll(shown);
        } finally {
            showing = false;
        }
        selected.set(select == null ? null : lines.stream()
                .filter(line -> line.claim().filter(select::equals).isPresent()).findFirst().orElse(null));
        showClaim();
        timesShown.set(timesShown.get() + 1);
    }

    private void showClaim() {
        Optional<Claim> claim = selectedClaim();
        claimText.set(claim.map(Claim::text).orElse(""));
        linked.setAll(claim.map(chosen -> draft.review().evidence(chosen)).orElse(List.of()).stream()
                .map(EvidenceRow::of).toList());
        linkable.setAll(claim.isEmpty() ? List.of() : manage.verifiedEvidence().stream()
                .filter(item -> !claim.get().evidence().contains(item.id())).map(EvidenceRow::of).toList());
        selectedLink.set(null);
        toLink.set(null);
        showState();
    }

    private void showState() {
        if (draft == null) {
            unsaved.set(false);
            exportable.set(false);
            profileNewer.set(false);
            checkText.set("");
            return;
        }
        DocumentReview review = draft.review();
        unsaved.set(isTyped() || unsavedDrafts.containsKey(version.id()));
        exportable.set(review.isExportable());
        int flagged = review.flagged().size();
        int claims = review.claims().size();
        List<String> state = new ArrayList<>();
        state.add(flagged == 0 ? "Every claim is supported by Verified evidence."
                : "Not supported: " + flagged + " of " + claims + (claims == 1 ? " claim." : " claims.")
                        + " Remove or support them to export.");
        if (!review.missingFields().isEmpty()) {
            state.add("Some work history, education or certifications here are no longer in your profile."
                    + " Choose \"Use current profile\" to export.");
        } else if (profileNewer.get()) {
            state.add("Your profile changed since. Choose \"Use current profile\" to update this resume.");
        }
        if (unsaved.get()) {
            state.add("Save the changes to export.");
        }
        if (nameMissing) {
            state.add("Your name is missing: enter it in the Profile tab.");
        }
        checkText.set(String.join(" ", state));
    }

    /** Whether a claim is chosen, so it can be edited. */
    BooleanBinding canEdit() {
        return Bindings.createBooleanBinding(
                () -> selected.get() != null && selected.get().claim().isPresent(), selected);
    }
}
