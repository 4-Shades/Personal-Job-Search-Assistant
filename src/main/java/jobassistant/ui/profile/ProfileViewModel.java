package jobassistant.ui.profile;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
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
import jobassistant.app.knowledge.ManageProfile;
import jobassistant.domain.UserEdit;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.JobTargets;
import jobassistant.domain.profile.ProfileSuggestion;
import jobassistant.domain.profile.StructuredField;

/**
 * The profile form: structured fields only the user changes (SRS-12) and job targets (SRS-30).
 * One form serves all three kinds of field; its labels follow the chosen kind.
 */
public final class ProfileViewModel {

    /** The kinds of structured field, with the form's labels for each. */
    public enum FieldKind {
        EMPLOYMENT("Employment", "Employer", "Job title", "Start (YYYY-MM)", "End (YYYY-MM, blank if current)",
                "start month", "end month"),
        EDUCATION("Education", "Institution", "Qualification", "Start (YYYY-MM)", "End (YYYY-MM, blank if ongoing)",
                "start month", "end month"),
        CERTIFICATION("Certification", "Name", "Issuer", "Issued (YYYY-MM)",
                "Expires (YYYY-MM, blank if it does not expire)", "issue month", "expiry month");

        private final String label;
        private final String first;
        private final String second;
        private final String start;
        private final String end;
        private final String startName;
        private final String endName;

        FieldKind(String label, String first, String second, String start, String end, String startName,
                String endName) {
            this.label = label;
            this.first = first;
            this.second = second;
            this.start = start;
            this.end = end;
            this.startName = startName;
            this.endName = endName;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** The arrangements a candidate can target; "not stated" describes jobs only. */
    public static final List<WorkArrangement> TARGETABLE = List.of(
            WorkArrangement.ONSITE, WorkArrangement.HYBRID, WorkArrangement.REMOTE);

    private final ManageProfile manage;
    private final Runnable changed;
    private final ObservableList<FieldRow> fields = FXCollections.observableArrayList();
    private final ObjectProperty<FieldRow> selected = new SimpleObjectProperty<>();
    private final ObjectProperty<FieldKind> kind = new SimpleObjectProperty<>(FieldKind.EMPLOYMENT);
    private final StringProperty first = new SimpleStringProperty("");
    private final StringProperty second = new SimpleStringProperty("");
    private final StringProperty start = new SimpleStringProperty("");
    private final StringProperty end = new SimpleStringProperty("");
    private final StringProperty error = new SimpleStringProperty("");
    private final StringProperty fullName = new SimpleStringProperty("");
    private final StringProperty email = new SimpleStringProperty("");
    private final StringProperty phone = new SimpleStringProperty("");
    private final StringProperty address = new SimpleStringProperty("");
    private final StringProperty contactMessage = new SimpleStringProperty("");
    private final StringProperty roles = new SimpleStringProperty("");
    private final StringProperty locations = new SimpleStringProperty("");
    private final Map<WorkArrangement, BooleanProperty> arrangements = new EnumMap<>(WorkArrangement.class);
    private final StringProperty targetsMessage = new SimpleStringProperty("");
    private final ObservableList<SuggestionRow> suggestions = FXCollections.observableArrayList();
    private final ObjectProperty<SuggestionRow> selectedSuggestion = new SimpleObjectProperty<>();

    public ProfileViewModel(ManageProfile manage) {
        this(manage, () -> { });
    }

    /** @param changed run after the profile or the targets changed, to rescore the jobs */
    public ProfileViewModel(ManageProfile manage, Runnable changed) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.changed = Objects.requireNonNull(changed, "changed");
        TARGETABLE.forEach(arrangement -> arrangements.put(arrangement, new SimpleBooleanProperty()));
        selected.addListener((observable, old, row) -> {
            if (row != null) {
                fill(row.field());
            }
        });
    }

    public void load() {
        show(manage.profile());
        ContactDetails contact = manage.contact();
        fullName.set(contact.fullName());
        email.set(contact.email());
        phone.set(contact.phone());
        address.set(contact.location());
        contactMessage.set("");
        JobTargets targets = manage.targets();
        roles.set(String.join("\n", targets.roles()));
        locations.set(String.join("\n", targets.locations()));
        arrangements.forEach((arrangement, ticked) -> ticked.set(targets.arrangements().contains(arrangement)));
        targetsMessage.set("");
    }

    public ObservableList<FieldRow> fields() {
        return fields;
    }

    public ObjectProperty<FieldRow> selected() {
        return selected;
    }

    public ObjectProperty<FieldKind> kind() {
        return kind;
    }

    public StringProperty first() {
        return first;
    }

    public StringProperty second() {
        return second;
    }

    public StringProperty start() {
        return start;
    }

    public StringProperty end() {
        return end;
    }

    public StringBinding firstLabel() {
        return label(kind -> kind.first);
    }

    public StringBinding secondLabel() {
        return label(kind -> kind.second);
    }

    public StringBinding startLabel() {
        return label(kind -> kind.start);
    }

    public StringBinding endLabel() {
        return label(kind -> kind.end);
    }

    public StringProperty error() {
        return error;
    }

    /** The name at the top of exported documents. */
    public StringProperty fullName() {
        return fullName;
    }

    public StringProperty email() {
        return email;
    }

    public StringProperty phone() {
        return phone;
    }

    /** Where the user lives, as documents show it. */
    public StringProperty address() {
        return address;
    }

    public StringProperty contactMessage() {
        return contactMessage;
    }

    public void saveContact() {
        try {
            manage.saveContact(new ContactDetails(fullName.get(), email.get(), phone.get(), address.get()),
                    UserEdit.fromUserAction());
            contactMessage.set("Contact details saved");
            changed.run();
        } catch (IllegalArgumentException e) {
            contactMessage.set(e.getMessage());
        }
    }

    public StringProperty roles() {
        return roles;
    }

    public StringProperty locations() {
        return locations;
    }

    /** The tick for one of {@link #TARGETABLE}. */
    public BooleanProperty arrangement(WorkArrangement arrangement) {
        BooleanProperty ticked = arrangements.get(arrangement);
        if (ticked == null) {
            throw new IllegalArgumentException(arrangement + " cannot be a target");
        }
        return ticked;
    }

    public StringProperty targetsMessage() {
        return targetsMessage;
    }

    /** Suggestions from imports, waiting for the user (SRS-12). */
    public ObservableList<SuggestionRow> suggestions() {
        return suggestions;
    }

    public ObjectProperty<SuggestionRow> selectedSuggestion() {
        return selectedSuggestion;
    }

    /** Lists suggestions not already listed. They are kept until accepted or dismissed, while the vault is open. */
    public void offer(List<ProfileSuggestion> offered) {
        for (ProfileSuggestion suggestion : offered) {
            boolean listed = suggestions.stream().anyMatch(row -> row.suggestion().field().equals(suggestion.field()));
            if (!listed) {
                suggestions.add(SuggestionRow.of(suggestion));
            }
        }
    }

    /** Adds the selected suggestion's field to the profile. */
    public void acceptSuggestion() {
        SuggestionRow row = selectedSuggestion.get();
        if (row != null) {
            change(() -> manage.accept(row.suggestion(), UserEdit.fromUserAction()), false);
            if (error.get().isEmpty()) {
                dropSuggestion(row);
            }
        }
    }

    /** Drops the selected suggestion without changing the profile. */
    public void dismissSuggestion() {
        SuggestionRow row = selectedSuggestion.get();
        if (row != null) {
            dropSuggestion(row);
        }
    }

    private void dropSuggestion(SuggestionRow row) {
        suggestions.remove(row);
        selectedSuggestion.set(null);
    }

    /** Clears the selection and the form for a new field. */
    public void newField() {
        selected.set(null);
        clearForm();
        error.set("");
    }

    public void add() {
        fromForm().ifPresent(field -> change(() -> manage.add(field, UserEdit.fromUserAction()), true));
    }

    public void saveChanges() {
        FieldRow row = selected.get();
        if (row == null) {
            return;
        }
        fromForm().ifPresent(field -> change(() -> manage.replace(row.field(), field, UserEdit.fromUserAction()),
                false, field));
    }

    public void remove() {
        FieldRow row = selected.get();
        if (row != null) {
            change(() -> manage.remove(row.field(), UserEdit.fromUserAction()), true);
        }
    }

    public void saveTargets() {
        Set<WorkArrangement> ticked = EnumSet.noneOf(WorkArrangement.class);
        arrangements.forEach((arrangement, tick) -> {
            if (tick.get()) {
                ticked.add(arrangement);
            }
        });
        try {
            manage.saveTargets(new JobTargets(lines(roles.get()), lines(locations.get()), ticked));
            targetsMessage.set("Targets saved");
            changed.run();
        } catch (IllegalArgumentException e) {
            targetsMessage.set(e.getMessage());
        }
    }

    private void change(java.util.function.Supplier<CandidateProfile> change, boolean clear) {
        change(change, clear, null);
    }

    private void change(java.util.function.Supplier<CandidateProfile> change, boolean clear,
            StructuredField select) {
        try {
            CandidateProfile profile = change.get();
            error.set("");
            if (clear) {
                selected.set(null);
                clearForm();
            }
            show(profile);
            changed.run();
            if (select != null) {
                fields.stream().filter(row -> row.field().equals(select)).findFirst().ifPresent(selected::set);
            }
        } catch (IllegalArgumentException e) {
            error.set(e.getMessage());
        }
    }

    private Optional<StructuredField> fromForm() {
        FieldKind chosen = kind.get();
        try {
            YearMonth from = month(start.get(), chosen.startName).orElseThrow(() -> monthProblem(chosen.startName));
            Optional<YearMonth> to = month(end.get(), chosen.endName);
            return Optional.of(switch (chosen) {
                case EMPLOYMENT -> new Employment(first.get(), second.get(), from, to);
                case EDUCATION -> new Education(first.get(), second.get(), from, to);
                case CERTIFICATION -> new Certification(first.get(), second.get(), from, to);
            });
        } catch (IllegalArgumentException e) {
            error.set(e.getMessage());
            return Optional.empty();
        }
    }

    private static Optional<YearMonth> month(String text, String name) {
        String stripped = text == null ? "" : text.strip();
        if (stripped.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(YearMonth.parse(stripped));
        } catch (DateTimeParseException e) {
            throw monthProblem(name);
        }
    }

    private static IllegalArgumentException monthProblem(String name) {
        return new IllegalArgumentException("Enter the " + name + " as YYYY-MM, for example 2025-06");
    }

    private void fill(StructuredField field) {
        error.set("");
        switch (field) {
            case Employment e -> fill(FieldKind.EMPLOYMENT, e.employer(), e.title(), e.start(), e.end());
            case Education e -> fill(FieldKind.EDUCATION, e.institution(), e.qualification(), e.start(), e.end());
            case Certification c -> fill(FieldKind.CERTIFICATION, c.name(), c.issuer(), c.issued(), c.expires());
        }
    }

    private void fill(FieldKind fieldKind, String firstValue, String secondValue, YearMonth from,
            Optional<YearMonth> to) {
        kind.set(fieldKind);
        first.set(firstValue);
        second.set(secondValue);
        start.set(from.toString());
        end.set(to.map(YearMonth::toString).orElse(""));
    }

    private void clearForm() {
        first.set("");
        second.set("");
        start.set("");
        end.set("");
    }

    private void show(CandidateProfile profile) {
        fields.setAll(profile.fields().stream().map(FieldRow::of).toList());
    }

    private StringBinding label(Function<FieldKind, String> text) {
        return Bindings.createStringBinding(() -> text.apply(kind.get()), kind);
    }

    private static List<String> lines(String text) {
        return text == null ? List.of() : Arrays.asList(text.split("\\R"));
    }
}
