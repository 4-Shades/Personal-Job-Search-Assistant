package jobassistant.ui.jobs;

import java.util.function.Function;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import jobassistant.ui.TextAreas;

/** The Jobs tab. All decisions are in {@link JobsViewModel}. */
public final class JobsView {

    private final VBox root;

    public JobsView(JobsViewModel model) {
        Button paste = button("pasteJob", "Paste a job...", model::startPaste);
        Label message = new Label();
        message.setId("jobMessage");
        message.setWrapText(true);
        message.textProperty().bind(model.message());

        TextField url = field("jobUrl", "https://", model.url());
        TextArea description = new TextArea();
        description.setId("jobDescription");
        description.setPromptText("Paste the whole job description");
        description.setPrefRowCount(6);
        description.setWrapText(true);
        description.textProperty().bindBidirectional(model.description());
        TextAreas.tabMovesFocus(description);
        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(6);
        row(form, 0, "Job URL", url);
        row(form, 1, "Description", description);
        row(form, 2, "Title (optional)", field("jobTitle", "", model.title()));
        row(form, 3, "Company (optional)", field("jobCompany", "", model.company()));
        row(form, 4, "Location (optional)", field("jobLocation", "", model.location()));
        row(form, 5, "Deadline (optional)", field("jobDeadline", "YYYY-MM-DD", model.deadline()));
        GridPane.setHgrow(description, Priority.ALWAYS);
        VBox pasteForm = new VBox(6, form, new HBox(8, button("saveJob", "Save job", model::savePasted),
                button("cancelPaste", "Cancel", model::cancelPaste)),
                new Label("Values you leave empty are recorded as not stated."));
        pasteForm.setId("pasteForm");
        pasteForm.visibleProperty().bind(model.pasting());
        pasteForm.managedProperty().bind(pasteForm.visibleProperty());
        model.pasting().addListener((observable, old, shown) -> {
            if (shown) {
                Platform.runLater(url::requestFocus);
            }
        });

        TableView<JobRow> table = new TableView<>(model.rows());
        table.setId("jobTable");
        table.setPlaceholder(new Label("No jobs yet. Paste one to start."));
        table.getColumns().add(column("Title", JobRow::title, 200));
        table.getColumns().add(column("Company", JobRow::company, 150));
        table.getColumns().add(column("Location", JobRow::location, 120));
        table.getColumns().add(column("Deadline", JobRow::deadline, 90));
        table.getColumns().add(column("Found", JobRow::found, 90));
        table.getColumns().add(column("Source", JobRow::source, 90));
        table.getColumns().add(column("Possible duplicate", JobRow::flag, 260));
        table.getColumns().add(column("URL", JobRow::url, 220));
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
                table.scrollTo(row);
            }
        });
        VBox.setVgrow(table, Priority.ALWAYS);

        Label flag = new Label();
        flag.setId("jobFlag");
        flag.textProperty().bind(model.selectedFlag());
        Button notDuplicate = button("notDuplicate", "Not a duplicate", model::notDuplicate);
        notDuplicate.disableProperty().bind(model.canResolve().not());
        Button merge = button("mergeDuplicate", "Merge", model::merge);
        merge.disableProperty().bind(model.canResolve().not());
        HBox review = new HBox(8, flag, notDuplicate, merge);
        review.visibleProperty().bind(model.canResolve());
        review.managedProperty().bind(review.visibleProperty());

        root = new VBox(8, new HBox(8, paste, message), pasteForm, table, review);
        root.setPadding(new Insets(12));
    }

    public Parent root() {
        return root;
    }

    private static TextField field(String id, String prompt, StringProperty value) {
        TextField field = new TextField();
        field.setId(id);
        field.setPromptText(prompt);
        field.textProperty().bindBidirectional(value);
        return field;
    }

    private static void row(GridPane form, int index, String caption, javafx.scene.Node field) {
        Label label = new Label(caption);
        label.setLabelFor(field);
        form.addRow(index, label, field);
    }

    private static TableColumn<JobRow, String> column(String title, Function<JobRow, String> value, double width) {
        TableColumn<JobRow, String> column = new TableColumn<>(title);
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
