package jobassistant.ui.knowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.ui.FilePicker;

/** The knowledge base view. All decisions are in {@link EvidenceViewModel}. */
public final class EvidenceView {

    /** A combo box entry: a value, or null for "all", with its label. */
    private record Choice<T>(T value, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private final VBox root;

    /** @param githubPicker shown below the import row when "Import from GitHub" is pressed */
    public EvidenceView(EvidenceViewModel model, ImportViewModel importer, FilePicker picker, Parent githubPicker) {
        TextField search = new TextField();
        search.setId("evidenceSearch");
        search.setPromptText("Search text or source");
        search.textProperty().bindBidirectional(model.search());
        HBox.setHgrow(search, Priority.ALWAYS);
        ComboBox<Choice<EvidenceType>> typeFilter = filter("typeFilter", "All types", EvidenceType.values(),
                EvidenceRow::label, model.typeFilter());
        ComboBox<Choice<EvidenceStatus>> statusFilter = filter("statusFilter", "All statuses",
                EvidenceStatus.values(), EvidenceRow::label, model.statusFilter());

        TableView<EvidenceRow> table = new TableView<>(model.rows());
        table.setId("evidenceTable");
        table.setPlaceholder(new Label("No evidence yet. Add an item below."));
        table.getColumns().add(column("Type", EvidenceRow::type, 110));
        table.getColumns().add(column("Text", EvidenceRow::text, 480));
        table.getColumns().add(column("Status", EvidenceRow::status, 90));
        table.getColumns().add(column("Source", EvidenceRow::source, 200));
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
        VBox.setVgrow(table, Priority.ALWAYS);

        ComboBox<EvidenceType> newType = new ComboBox<>();
        newType.setId("newType");
        newType.getItems().setAll(EvidenceType.values());
        newType.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(EvidenceType type) {
                return type == null ? "" : EvidenceRow.label(type);
            }

            @Override
            public EvidenceType fromString(String text) {
                return null;
            }
        });
        newType.valueProperty().bindBidirectional(model.newType());
        newType.disableProperty().bind(model.canEdit());
        TextField text = new TextField();
        text.setId("evidenceText");
        text.setPromptText("What you did, know or hold");
        text.textProperty().bindBidirectional(model.text());
        text.setOnAction(event -> {
            if (model.canEdit().get()) {
                model.saveChanges();
            } else {
                model.add();
            }
        });
        HBox.setHgrow(text, Priority.ALWAYS);
        Button add = button("addEvidence", "Add", model::add);
        add.disableProperty().bind(model.canEdit());
        Button save = button("saveEvidence", "Save changes", model::saveChanges);
        save.disableProperty().bind(model.canEdit().not());
        Button confirm = button("confirmEvidence", "Confirm", model::confirmSelected);
        confirm.disableProperty().bind(model.canConfirm().not());
        Button delete = button("deleteEvidence", "Delete...", model::requestDelete);
        delete.disableProperty().bind(model.canEdit().not());
        Button newItem = button("newEvidence", "New", model::newItem);

        Label prompt = new Label();
        prompt.setId("deletePrompt");
        prompt.textProperty().bind(model.deletePrompt());
        Button yes = button("deleteYes", "Delete", model::confirmDelete);
        Button no = button("deleteNo", "Keep", model::cancelDelete);
        HBox deleteBar = new HBox(8, prompt, yes, no);
        deleteBar.setId("deleteBar");
        deleteBar.visibleProperty().bind(model.deletePending());
        deleteBar.managedProperty().bind(deleteBar.visibleProperty());
        model.deletePending().addListener((observable, old, pending) -> {
            if (pending) {
                no.requestFocus();
            }
        });
        table.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DELETE) {
                model.requestDelete();
                event.consume();
            }
        });

        Label error = new Label();
        error.setId("evidenceError");
        error.textProperty().bind(model.error());
        error.setStyle("-fx-text-fill: #a4262c;");

        Button importFile = new Button("Import file...");
        importFile.setId("importFile");
        importFile.disableProperty().bind(importer.importing());
        importFile.setOnAction(event -> picker.pick(importFile.getScene().getWindow()).ifPresent(importer::importFile));
        Label importMessage = new Label();
        importMessage.setId("importMessage");
        importMessage.setWrapText(true);
        importMessage.textProperty().bind(importer.message());

        Button github = new Button("Import from GitHub...");
        github.setId("githubImport");
        githubPicker.setVisible(false);
        githubPicker.managedProperty().bind(githubPicker.visibleProperty());
        github.setOnAction(event -> githubPicker.setVisible(!githubPicker.isVisible()));

        root = new VBox(8,
                new HBox(8, importFile, github, importMessage),
                githubPicker,
                new HBox(8, search, typeFilter, statusFilter),
                table,
                new HBox(8, newType, text),
                new HBox(8, add, save, confirm, delete, newItem),
                deleteBar,
                error);
        root.setPadding(new Insets(12));
    }

    public Parent root() {
        return root;
    }

    private static <T> ComboBox<Choice<T>> filter(String id, String allLabel, T[] values,
            Function<T, String> label, ObjectProperty<T> target) {
        List<Choice<T>> choices = new ArrayList<>();
        choices.add(new Choice<>(null, allLabel));
        for (T value : values) {
            choices.add(new Choice<>(value, label.apply(value)));
        }
        ComboBox<Choice<T>> box = new ComboBox<>();
        box.setId(id);
        box.getItems().setAll(choices);
        box.getSelectionModel().selectFirst();
        box.valueProperty().addListener((observable, old, choice) -> target.set(choice == null ? null : choice.value()));
        return box;
    }

    private static TableColumn<EvidenceRow, String> column(String title, Function<EvidenceRow, String> value,
            double width) {
        TableColumn<EvidenceRow, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        column.setPrefWidth(width);
        return column;
    }

    private static Button button(String id, String label, Runnable action) {
        Button button = new Button(label);
        button.setId(id);
        button.setOnAction(event -> action.run());
        return button;
    }
}
