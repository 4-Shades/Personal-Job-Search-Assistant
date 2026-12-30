package jobassistant.ui.document;

import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import jobassistant.ui.SavePicker;
import jobassistant.ui.TextAreas;

/** The Documents tab. All decisions are in {@link DocumentsViewModel}. */
public final class DocumentsView {

    private final VBox root;

    public DocumentsView(DocumentsViewModel model, SavePicker savePicker) {
        Label job = label("documentJob");
        job.textProperty().bind(model.jobText());
        Button generate = new Button("Generate resume and cover letter");
        generate.setId("generateDocuments");
        generate.setOnAction(event -> model.generate());
        generate.disableProperty().bind(model.canGenerate().not());
        ProgressIndicator progress = new ProgressIndicator();
        progress.setId("documentProgress");
        progress.setPrefSize(18, 18);
        progress.visibleProperty().bind(model.generating());
        progress.managedProperty().bind(progress.visibleProperty());
        HBox actions = new HBox(8, job, generate, progress);
        actions.setAlignment(Pos.CENTER_LEFT);
        Label message = label("documentMessage");
        message.textProperty().bind(model.message());

        ListView<VersionRow> versions = new ListView<>(model.versions());
        versions.setId("documentVersions");
        versions.setPrefWidth(210);
        versions.setMinWidth(150);
        versions.setPlaceholder(new Label("No documents for this job yet."));
        versions.getSelectionModel().selectedItemProperty().addListener((observable, old, row) -> {
            if (row != null) {
                model.selected().set(row);
            }
        });
        model.selected().addListener((observable, old, row) -> {
            if (row == null) {
                versions.getSelectionModel().clearSelection();
            } else if (row != versions.getSelectionModel().getSelectedItem()) {
                versions.getSelectionModel().select(row);
            }
        });
        Parent review = review(model.review(), savePicker);
        HBox.setHgrow(review, Priority.ALWAYS);
        HBox documents = new HBox(8, versions, review);
        VBox.setVgrow(documents, Priority.ALWAYS);

        root = new VBox(8, actions, message, documents);
        root.setPadding(new Insets(12));
    }

    public Parent root() {
        return root;
    }

    /** Each claim beside its evidence, and below them the form for the chosen claim. */
    private static Parent review(ReviewViewModel model, SavePicker savePicker) {
        TableView<ReviewLine> table = new TableView<>(model.lines());
        table.setId("documentLines");
        table.setMinHeight(120);
        table.setPlaceholder(new Label("The selected document is shown here."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(column("Document", ReviewLine::text, 340));
        table.getColumns().add(column("Evidence", ReviewLine::evidence, 260));
        table.getColumns().add(column("Check", ReviewLine::check, 160));
        table.getSelectionModel().selectedItemProperty().addListener((observable, old, line) -> {
            if (line != null) {
                model.select(line);
            }
        });
        model.selected().addListener((observable, old, line) -> showSelection(table, line));
        model.timesShown().addListener((observable, old, times) -> showSelection(table, model.selected().get()));
        VBox.setVgrow(table, Priority.ALWAYS);

        Label check = label("documentCheck");
        check.textProperty().bind(model.checkText());
        Label message = label("reviewMessage");
        message.textProperty().bind(model.message());
        message.visibleProperty().bind(message.textProperty().isNotEmpty());
        message.managedProperty().bind(message.visibleProperty());
        Button save = button("saveDocument", "Save as new version", model::save);
        save.disableProperty().bind(model.unsaved().not());
        Button profile = button("useCurrentProfile", "Use current profile", model::useCurrentProfile);
        profile.visibleProperty().bind(model.profileNewer());
        profile.managedProperty().bind(profile.visibleProperty());
        Button export = button("exportDocument", "Export to DOCX...", () -> { });
        export.setOnAction(event -> savePicker.pick(export.getScene().getWindow(), model.suggestedName())
                .ifPresent(model::export));
        export.disableProperty().bind(model.canExport().not());
        return new VBox(8, table, editor(model), check, new HBox(8, save, profile, export), message);
    }

    /** Changes the chosen claim's text and links, or removes it. */
    private static Parent editor(ReviewViewModel model) {
        TextArea text = new TextArea();
        text.setId("claimText");
        text.setPrefRowCount(2);
        text.setWrapText(true);
        text.textProperty().bindBidirectional(model.claimText());
        TextAreas.tabMovesFocus(text);
        Label caption = new Label("Selected claim");
        caption.setLabelFor(text);
        Button apply = button("applyClaim", "Check change", model::apply);
        Button remove = button("removeClaim", "Remove claim", model::removeClaim);
        HBox claim = new HBox(8, text, new VBox(4, apply, remove));
        HBox.setHgrow(text, Priority.ALWAYS);

        ListView<EvidenceRow> linked = new ListView<>(model.linked());
        linked.setId("claimEvidence");
        linked.setPrefHeight(56);
        linked.setPlaceholder(new Label("No evidence is linked."));
        linked.getSelectionModel().selectedItemProperty()
                .addListener((observable, old, row) -> model.selectedLink().set(row));
        HBox.setHgrow(linked, Priority.ALWAYS);
        Button unlink = button("unlinkEvidence", "Unlink", model::unlink);
        unlink.disableProperty().bind(model.selectedLink().isNull());
        ComboBox<EvidenceRow> other = new ComboBox<>(model.linkable());
        other.setId("evidenceToLink");
        other.setPromptText("Other Verified evidence");
        other.setPrefWidth(260);
        other.valueProperty().bindBidirectional(model.toLink());
        Button link = button("linkEvidence", "Link", model::link);
        link.disableProperty().bind(model.toLink().isNull());
        HBox evidence = new HBox(8, linked, unlink, other, link);

        VBox editor = new VBox(6, caption, claim, evidence);
        editor.visibleProperty().bind(model.canEdit());
        editor.managedProperty().bind(editor.visibleProperty());
        return editor;
    }

    private static void showSelection(TableView<ReviewLine> table, ReviewLine line) {
        if (line == null) {
            table.getSelectionModel().clearSelection();
        } else if (line != table.getSelectionModel().getSelectedItem()) {
            table.getSelectionModel().select(line);
        }
    }

    private static TableColumn<ReviewLine, String> column(String title, Function<ReviewLine, String> value,
            double width) {
        TableColumn<ReviewLine, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        column.setCellFactory(list -> new WrappingCell());
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setReorderable(false);
        return column;
    }

    private static Button button(String id, String label, Runnable action) {
        Button button = new Button(label);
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

    /** Shows a long text on several rows. Plain text, so nothing in it is ever run (SRS-88). */
    private static final class WrappingCell extends TableCell<ReviewLine, String> {

        private final Text content = new Text();

        WrappingCell() {
            content.wrappingWidthProperty().bind(widthProperty().subtract(12));
            content.fillProperty().bind(textFillProperty());
        }

        @Override
        protected void updateItem(String text, boolean empty) {
            super.updateItem(text, empty);
            content.setText(empty || text == null ? "" : text);
            setGraphic(empty ? null : content);
        }
    }
}
