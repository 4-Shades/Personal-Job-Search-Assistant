package jobassistant.ui.application;

import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import jobassistant.domain.document.DocumentKind;
import jobassistant.ui.SavePicker;
import jobassistant.ui.document.VersionRow;

/** The Applications tab. All decisions are in {@link ApplicationsViewModel}. */
public final class ApplicationsView {

    private final VBox root;

    public ApplicationsView(ApplicationsViewModel model, SavePicker savePicker) {
        Label job = label("applicationJob");
        job.textProperty().bind(model.jobText());
        Button prepare = button("prepareApplication", "Prepare application", model::prepare);
        prepare.disableProperty().bind(model.canPrepare().not());
        HBox actions = new HBox(8, job, prepare);
        actions.setAlignment(Pos.CENTER_LEFT);
        Label message = label("applicationMessage");
        message.textProperty().bind(model.message());

        TableView<ApplicationRow> table = new TableView<>(model.applications());
        table.setId("applicationTable");
        table.setPrefWidth(400);
        table.setMinWidth(400);
        table.setPlaceholder(new Label("No applications yet."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(column("Position", ApplicationRow::position, 130));
        table.getColumns().add(column("Company", ApplicationRow::company, 100));
        table.getColumns().add(column("Status", ApplicationRow::status, 70));
        table.getColumns().add(column("Date", ApplicationRow::date, 110));
        table.getSelectionModel().selectedItemProperty().addListener((observable, old, row) -> {
            if (row != null) {
                model.selected().set(row);
            }
        });
        model.selected().addListener((observable, old, row) -> {
            if (row == null) {
                table.getSelectionModel().clearSelection();
            } else if (row != table.getSelectionModel().getSelectedItem()) {
                table.getSelectionModel().select(row);
            }
        });
        Parent details = details(model, savePicker);
        HBox.setHgrow(details, Priority.ALWAYS);
        HBox content = new HBox(8, table, details);
        VBox.setVgrow(content, Priority.ALWAYS);

        root = new VBox(8, actions, message, content);
        root.setPadding(new Insets(12));
    }

    public Parent root() {
        return root;
    }

    private static Parent details(ApplicationsViewModel model, SavePicker savePicker) {
        Label status = label("applicationStatus");
        status.textProperty().bind(model.statusText());
        status.setStyle("-fx-font-weight: bold;");
        Label documents = label("applicationDocuments");
        documents.textProperty().bind(model.documentsText());
        Label page = label("applicationPage");
        page.textProperty().bind(model.pageText());

        Button approve = button("approveApplication", "Approve", model::approve);
        approve.disableProperty().bind(model.canApprove().not());
        Button open = button("openApplicationPage", "Open application page", model::openPage);
        open.disableProperty().bind(model.canOpenPage().not());
        Button applied = button("markApplied", "Mark as applied", model::markApplied);
        applied.disableProperty().bind(model.canApply().not());

        VBox details = new VBox(8, status, documents, files(model, savePicker), fields(model), page,
                new HBox(8, approve, open, applied), warning(model));
        details.visibleProperty().bind(model.selected().isNotNull());
        return details;
    }

    /** Replaces a document in the package, or writes one to a file to upload it. */
    private static Node files(ApplicationsViewModel model, SavePicker savePicker) {
        ComboBox<VersionRow> version = new ComboBox<>(model.versions());
        version.setId("applicationVersion");
        version.setPromptText("Saved documents");
        version.setPrefWidth(250);
        version.valueProperty().bindBidirectional(model.versionToUse());
        version.disableProperty().bind(model.canEdit().not());
        Button use = button("useVersion", "Put in package", model::useDocument);
        use.disableProperty().bind(model.canEdit().not().or(model.versionToUse().isNull()));
        return new HBox(8, version, use, save("saveResume", "Save resume...", DocumentKind.RESUME, model, savePicker),
                save("saveLetter", "Save letter...", DocumentKind.COVER_LETTER, model, savePicker));
    }

    private static Button save(String id, String text, DocumentKind kind, ApplicationsViewModel model,
            SavePicker savePicker) {
        Button save = button(id, text, () -> { });
        save.setMinWidth(Button.USE_PREF_SIZE);
        save.setOnAction(event -> model.suggestedName(kind)
                .flatMap(name -> savePicker.pick(save.getScene().getWindow(), name))
                .ifPresent(target -> model.saveDocument(kind, target)));
        save.disableProperty().bind(model.busy());
        model.selected().addListener((observable, old, row) -> show(save, model.suggestedName(kind).isPresent()));
        show(save, model.suggestedName(kind).isPresent());
        return save;
    }

    private static Node fields(ApplicationsViewModel model) {
        TableView<FieldRow> table = new TableView<>(model.fields());
        table.setId("applicationFields");
        table.setMinHeight(90);
        table.setPlaceholder(new Label("No values. Enter your contact details in the Profile tab, or add values here."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(column("Field", FieldRow::name, 140));
        table.getColumns().add(column("Value", FieldRow::value, 260));
        table.getSelectionModel().selectedItemProperty().addListener((observable, old, field) -> {
            if (field != null) {
                model.choose(field);
            }
        });
        VBox.setVgrow(table, Priority.ALWAYS);

        TextField name = field("fieldName", "Field, such as Expected salary");
        name.textProperty().bindBidirectional(model.fieldName());
        TextField value = field("fieldValue", "Value");
        value.textProperty().bindBidirectional(model.fieldValue());
        value.setOnAction(event -> model.setField());
        HBox.setHgrow(value, Priority.ALWAYS);
        Button set = button("setField", "Set value", model::setField);
        Button remove = button("removeField", "Remove", model::removeField);
        HBox form = new HBox(8, name, value, set, remove);
        form.disableProperty().bind(model.canEdit().not());

        VBox fields = new VBox(6, table, form);
        VBox.setVgrow(fields, Priority.ALWAYS);
        return fields;
    }

    /** Shown until the user decides whether to apply for the same position again (SRS-51). */
    private static Node warning(ApplicationsViewModel model) {
        Label text = label("appliedBefore");
        text.textProperty().bind(model.warning());
        text.setMinHeight(Label.USE_PREF_SIZE);
        // "Cancel" comes first: it gets the focus from "Approve", so pressing twice approves nothing.
        VBox warning = new VBox(6, text, new HBox(8, button("cancelApproval", "Cancel", model::cancelApproval),
                button("approveAnyway", "Approve anyway", model::approveAnyway)));
        warning.setPadding(new Insets(8));
        warning.setStyle("-fx-background-color: #fff4ce;");
        warning.visibleProperty().bind(model.warning().isNotEmpty());
        warning.managedProperty().bind(warning.visibleProperty());
        return warning;
    }

    private static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    private static TextField field(String id, String prompt) {
        TextField field = new TextField();
        field.setId(id);
        field.setPromptText(prompt);
        field.setAccessibleText(prompt);
        field.setPrefColumnCount(16);
        return field;
    }

    private static <S> TableColumn<S, String> column(String title, Function<S, String> value, double width) {
        TableColumn<S, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setReorderable(false);
        return column;
    }

    private static Button button(String id, String text, Runnable action) {
        Button button = new Button(text);
        button.setId(id);
        button.setOnAction(event -> action.run());
        return button;
    }

    private static Label label(String id) {
        Label label = new Label();
        label.setId(id);
        label.setWrapText(true);
        return label;
    }
}
