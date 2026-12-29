package jobassistant.ui.knowledge;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import jobassistant.app.knowledge.EvidenceFilter;
import jobassistant.app.knowledge.EvidenceNotFoundException;
import jobassistant.app.knowledge.ManageEvidence;
import jobassistant.domain.UserEdit;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;

/**
 * The knowledge base view (SRS-1): list, filter, add, edit, confirm and delete evidence
 * (SRS-8 to SRS-10). The {@link UserEdit} for each change is created here, at the user's action.
 */
public final class EvidenceViewModel {

    private final ManageEvidence manage;
    private final Runnable changed;
    private final ObservableList<EvidenceRow> all = FXCollections.observableArrayList();
    private final FilteredList<EvidenceRow> rows = new FilteredList<>(all);
    private final StringProperty search = new SimpleStringProperty("");
    private final ObjectProperty<EvidenceType> typeFilter = new SimpleObjectProperty<>();
    private final ObjectProperty<EvidenceStatus> statusFilter = new SimpleObjectProperty<>();
    private final ObjectProperty<EvidenceRow> selected = new SimpleObjectProperty<>();
    private final ObjectProperty<EvidenceType> newType = new SimpleObjectProperty<>(EvidenceType.SKILL);
    private final StringProperty text = new SimpleStringProperty("");
    private final StringProperty error = new SimpleStringProperty("");
    private final BooleanProperty deletePending = new SimpleBooleanProperty();
    private final StringProperty deletePrompt = new SimpleStringProperty("");
    private final BooleanBinding canEdit = selected.isNotNull();
    private final BooleanBinding canConfirm = Bindings.createBooleanBinding(
            () -> selected.get() != null && !selected.get().item().isVerified(), selected);

    public EvidenceViewModel(ManageEvidence manage) {
        this(manage, () -> { });
    }

    /** @param changed told whenever the evidence was loaded again, after any change or import */
    public EvidenceViewModel(ManageEvidence manage, Runnable changed) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.changed = Objects.requireNonNull(changed, "changed");
        search.addListener((observable, old, value) -> applyFilter());
        typeFilter.addListener((observable, old, value) -> applyFilter());
        statusFilter.addListener((observable, old, value) -> applyFilter());
        selected.addListener((observable, old, row) -> {
            deletePending.set(false);
            if (row != null) {
                text.set(row.item().text());
                newType.set(row.item().type());
                error.set("");
            }
        });
    }

    public void load() {
        refresh(null);
    }

    /** The rows that pass the filters. */
    public ObservableList<EvidenceRow> rows() {
        return rows;
    }

    public StringProperty search() {
        return search;
    }

    /** Null shows every type. */
    public ObjectProperty<EvidenceType> typeFilter() {
        return typeFilter;
    }

    /** Null shows every status. */
    public ObjectProperty<EvidenceStatus> statusFilter() {
        return statusFilter;
    }

    public ObjectProperty<EvidenceRow> selected() {
        return selected;
    }

    /** The type for a new item; shows the selected item's type. */
    public ObjectProperty<EvidenceType> newType() {
        return newType;
    }

    public StringProperty text() {
        return text;
    }

    public StringProperty error() {
        return error;
    }

    public BooleanProperty deletePending() {
        return deletePending;
    }

    public StringProperty deletePrompt() {
        return deletePrompt;
    }

    public BooleanBinding canEdit() {
        return canEdit;
    }

    public BooleanBinding canConfirm() {
        return canConfirm;
    }

    /** Clears the selection and the form for a new item. */
    public void newItem() {
        selected.set(null);
        text.set("");
        error.set("");
    }

    public void add() {
        attempt(() -> manage.add(newType.get(), text.get(), UserEdit.fromUserAction())).ifPresent(item -> {
            selected.set(null);
            text.set("");
            refresh(null);
        });
    }

    public void saveChanges() {
        EvidenceRow row = selected.get();
        if (row != null) {
            attempt(() -> manage.changeText(row.item().id(), text.get(), UserEdit.fromUserAction()))
                    .ifPresent(item -> refresh(item.id()));
        }
    }

    public void confirmSelected() {
        EvidenceRow row = selected.get();
        if (row != null) {
            attempt(() -> manage.confirm(row.item().id(), UserEdit.fromUserAction()))
                    .ifPresent(item -> refresh(item.id()));
        }
    }

    /** Asks before deleting: deletion cannot be undone. */
    public void requestDelete() {
        EvidenceRow row = selected.get();
        if (row != null) {
            deletePrompt.set("Delete \"" + row.text() + "\"? This cannot be undone.");
            deletePending.set(true);
        }
    }

    public void confirmDelete() {
        EvidenceRow row = selected.get();
        if (!deletePending.get() || row == null) {
            return;
        }
        manage.delete(row.item().id(), UserEdit.fromUserAction());
        deletePending.set(false);
        newItem();
        refresh(null);
    }

    public void cancelDelete() {
        deletePending.set(false);
    }

    private Optional<EvidenceItem> attempt(Supplier<EvidenceItem> change) {
        try {
            EvidenceItem item = change.get();
            error.set("");
            return Optional.of(item);
        } catch (IllegalArgumentException | EvidenceNotFoundException e) {
            error.set(e.getMessage());
            return Optional.empty();
        }
    }

    private void refresh(EvidenceId keepSelected) {
        all.setAll(manage.all().stream().map(EvidenceRow::of).toList());
        if (keepSelected != null) {
            all.stream().filter(row -> row.item().id().equals(keepSelected)).findFirst().ifPresent(selected::set);
        }
        changed.run();
    }

    private void applyFilter() {
        EvidenceFilter filter = new EvidenceFilter(Optional.ofNullable(typeFilter.get()),
                Optional.ofNullable(statusFilter.get()), search.get());
        rows.setPredicate(row -> filter.matches(row.item()));
    }
}
