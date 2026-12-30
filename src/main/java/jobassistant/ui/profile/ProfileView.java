package jobassistant.ui.profile;

import java.util.Map;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.ui.TextAreas;
import jobassistant.ui.profile.ProfileViewModel.FieldKind;

/** The profile view: structured fields, then job targets. All decisions are in {@link ProfileViewModel}. */
public final class ProfileView {

    private static final Map<WorkArrangement, String> ARRANGEMENT_LABELS = Map.of(
            WorkArrangement.ONSITE, "On-site", WorkArrangement.HYBRID, "Hybrid", WorkArrangement.REMOTE, "Remote");

    private final ScrollPane root;

    public ProfileView(ProfileViewModel model) {
        ListView<FieldRow> list = new ListView<>(model.fields());
        list.setId("profileFields");
        list.setPrefHeight(160);
        list.setPlaceholder(new Label("No work history, education or certifications yet."));
        list.getSelectionModel().selectedItemProperty().addListener((observable, old, row) -> {
            if (row != null) {
                model.selected().set(row);
            }
        });
        model.selected().addListener((observable, old, row) -> {
            if (row == null) {
                list.getSelectionModel().clearSelection();
            } else if (row != list.getSelectionModel().getSelectedItem()) {
                list.getSelectionModel().select(row);
            }
        });

        ComboBox<FieldKind> kind = new ComboBox<>();
        kind.setId("profileKind");
        kind.getItems().setAll(FieldKind.values());
        kind.valueProperty().bindBidirectional(model.kind());
        Runnable addOrSave = () -> {
            if (model.selected().get() == null) {
                model.add();
            } else {
                model.saveChanges();
            }
        };
        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(6);
        form.addRow(0, new Label("Kind"), kind);
        row(form, 1, "profileFirst", model.firstLabel(), model.first(), addOrSave);
        row(form, 2, "profileSecond", model.secondLabel(), model.second(), addOrSave);
        row(form, 3, "profileStart", model.startLabel(), model.start(), addOrSave);
        row(form, 4, "profileEnd", model.endLabel(), model.end(), addOrSave);

        Button add = button("addField", "Add", model::add);
        add.disableProperty().bind(model.selected().isNotNull());
        Button save = button("saveField", "Save changes", model::saveChanges);
        save.disableProperty().bind(model.selected().isNull());
        Button remove = button("removeField", "Remove", model::remove);
        remove.disableProperty().bind(model.selected().isNull());
        Button newField = button("newField", "New", model::newField);
        Label error = new Label();
        error.setId("profileError");
        error.textProperty().bind(model.error());
        error.setStyle("-fx-text-fill: #a4262c;");

        GridPane contact = new GridPane();
        contact.setHgap(8);
        contact.setVgap(6);
        row(contact, 0, "contactName", "Full name", model.fullName(), model::saveContact);
        row(contact, 1, "contactEmail", "Email", model.email(), model::saveContact);
        row(contact, 2, "contactPhone", "Phone", model.phone(), model::saveContact);
        row(contact, 3, "contactLocation", "Location", model.address(), model::saveContact);
        Label contactMessage = new Label();
        contactMessage.setId("contactMessage");
        contactMessage.textProperty().bind(model.contactMessage());

        TextArea roles = lines("targetRoles", model.roles());
        TextArea locations = lines("targetLocations", model.locations());
        HBox ticks = new HBox(12);
        for (WorkArrangement arrangement : ProfileViewModel.TARGETABLE) {
            CheckBox tick = new CheckBox(ARRANGEMENT_LABELS.get(arrangement));
            String name = arrangement.name();
            tick.setId("target" + name.charAt(0) + name.substring(1).toLowerCase(java.util.Locale.ROOT));
            tick.selectedProperty().bindBidirectional(model.arrangement(arrangement));
            ticks.getChildren().add(tick);
        }
        Button saveTargets = button("saveTargets", "Save targets", model::saveTargets);
        Label targetsMessage = new Label();
        targetsMessage.setId("targetsMessage");
        targetsMessage.textProperty().bind(model.targetsMessage());

        ListView<SuggestionRow> suggestionList = new ListView<>(model.suggestions());
        suggestionList.setId("profileSuggestions");
        suggestionList.setPrefHeight(100);
        suggestionList.getSelectionModel().selectedItemProperty()
                .addListener((observable, old, row) -> model.selectedSuggestion().set(row));
        model.selectedSuggestion().addListener((observable, old, row) -> {
            if (row == null) {
                suggestionList.getSelectionModel().clearSelection();
            }
        });
        Button accept = button("acceptSuggestion", "Add to profile", model::acceptSuggestion);
        accept.disableProperty().bind(model.selectedSuggestion().isNull());
        Button dismiss = button("dismissSuggestion", "Dismiss", model::dismissSuggestion);
        dismiss.disableProperty().bind(model.selectedSuggestion().isNull());
        VBox suggestionBox = new VBox(6, heading("Suggested from imports"),
                new Label("Check each one. Nothing joins your profile until you add it."),
                suggestionList, new HBox(8, accept, dismiss));
        suggestionBox.visibleProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(model.suggestions()));
        suggestionBox.managedProperty().bind(suggestionBox.visibleProperty());

        VBox content = new VBox(8,
                suggestionBox,
                heading("Contact details"),
                new Label("Shown at the top of your documents. Never given to the language model."),
                contact, new HBox(8, button("saveContact", "Save contact details", model::saveContact), contactMessage),
                heading("Work history, education and certifications"),
                new Label("Only you can change these. Imports offer them as suggestions."),
                list, form, new HBox(8, add, save, remove, newField), error,
                heading("Job targets"),
                new Label("Target roles, one per line"), roles,
                new Label("Target locations, one per line"), locations,
                new Label("Work arrangements"), ticks,
                new HBox(8, saveTargets, targetsMessage));
        content.setPadding(new Insets(12));
        root = new ScrollPane(content);
        root.setFitToWidth(true);
    }

    public Parent root() {
        return root;
    }

    private static void row(GridPane form, int index, String id, StringBinding label, StringProperty value,
            Runnable onEnter) {
        Label caption = new Label();
        caption.textProperty().bind(label);
        row(form, index, id, caption, value, onEnter);
    }

    private static void row(GridPane form, int index, String id, String label, StringProperty value,
            Runnable onEnter) {
        row(form, index, id, new Label(label), value, onEnter);
    }

    private static void row(GridPane form, int index, String id, Label caption, StringProperty value,
            Runnable onEnter) {
        TextField field = new TextField();
        field.setId(id);
        field.setPrefColumnCount(30);
        field.textProperty().bindBidirectional(value);
        field.setOnAction(event -> onEnter.run());
        caption.setLabelFor(field);
        form.addRow(index, caption, field);
    }

    /** A text area where Tab moves focus, as in every other field, instead of typing a tab (SRS-72). */
    private static TextArea lines(String id, StringProperty value) {
        TextArea area = new TextArea();
        area.setId(id);
        area.setPrefRowCount(3);
        area.textProperty().bindBidirectional(value);
        return TextAreas.tabMovesFocus(area);
    }

    private static Label heading(String text) {
        Label heading = new Label(text);
        heading.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        return heading;
    }

    private static Button button(String id, String label, Runnable action) {
        Button button = new Button(label);
        button.setId(id);
        button.setOnAction(event -> action.run());
        return button;
    }
}
