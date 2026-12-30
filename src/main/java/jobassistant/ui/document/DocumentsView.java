package jobassistant.ui.document;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** The Documents tab. All decisions are in {@link DocumentsViewModel}. */
public final class DocumentsView {

    private final VBox root;

    public DocumentsView(DocumentsViewModel model) {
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
        versions.setPrefWidth(280);
        versions.setMinWidth(220);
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
        ListView<String> lines = new ListView<>(model.lines());
        lines.setId("documentLines");
        lines.setPlaceholder(new Label("The selected document is shown here."));
        lines.setCellFactory(list -> new WrappingCell());
        HBox.setHgrow(lines, Priority.ALWAYS);
        HBox documents = new HBox(8, versions, lines);
        VBox.setVgrow(documents, Priority.ALWAYS);
        Label check = label("documentCheck");
        check.textProperty().bind(model.checkText());

        root = new VBox(8, actions, message, documents, check);
        root.setPadding(new Insets(12));
    }

    public Parent root() {
        return root;
    }

    private static Label label(String id) {
        Label label = new Label();
        label.setId(id);
        label.setWrapText(true);
        return label;
    }

    /** Shows a long line on several rows instead of scrolling sideways. */
    private static final class WrappingCell extends ListCell<String> {

        WrappingCell() {
            setWrapText(true);
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(String line, boolean empty) {
            super.updateItem(line, empty);
            setText(empty ? null : line);
        }
    }
}
