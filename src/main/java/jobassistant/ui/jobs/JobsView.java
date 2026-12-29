package jobassistant.ui.jobs;

import java.util.List;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import jobassistant.domain.source.SourceKind;
import jobassistant.ui.TextAreas;

/** The Jobs tab. All decisions are in {@link JobsViewModel}. */
public final class JobsView {

    private final VBox root;

    public JobsView(JobsViewModel model, SourcesViewModel sources) {
        Button paste = button("pasteJob", "Paste a job...", model::startPaste);
        Button run = button("runDiscovery", "Run discovery now", sources::runDiscovery);
        run.disableProperty().bind(sources.running());
        Parent sourcePanel = sourcePanel(sources);
        sourcePanel.setVisible(false);
        sourcePanel.managedProperty().bind(sourcePanel.visibleProperty());
        Button manageSources = button("manageSources", "Job sources...",
                () -> sourcePanel.setVisible(!sourcePanel.isVisible()));
        Label sourceMessage = new Label();
        sourceMessage.setId("discoveryMessage");
        sourceMessage.textProperty().bind(sources.message());
        ListView<String> log = new ListView<>(sources.log());
        log.setId("discoveryLog");
        log.setPrefHeight(110);
        log.visibleProperty().bind(Bindings.isNotEmpty(sources.log()));
        log.managedProperty().bind(log.visibleProperty());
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
        table.getColumns().add(column("Analysis", JobRow::analysis, 100));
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

        root = new VBox(8, new HBox(8, paste, run, manageSources, sourceMessage), sourcePanel, log,
                new HBox(8, message), pasteForm, table, review, analysisPanel(model));
        root.setPadding(new Insets(12));
    }

    public Parent root() {
        return root;
    }

    /**
     * The selected job's requirements beside its description. Both are plain text controls, so nothing
     * a listing contains is ever run (SRS-88).
     */
    private static Parent analysisPanel(JobsViewModel model) {
        Button analyze = button("analyzeJob", "Analyze", model::analyze);
        analyze.disableProperty().bind(model.canAnalyze().not());
        ProgressIndicator progress = new ProgressIndicator();
        progress.setId("analysisProgress");
        progress.setPrefSize(18, 18);
        progress.visibleProperty().bind(model.analyzing());
        progress.managedProperty().bind(progress.visibleProperty());
        Label message = new Label();
        message.setId("analysisMessage");
        message.setWrapText(true);
        message.textProperty().bind(model.analysisMessage());

        ListView<String> requirements = new ListView<>();
        requirements.setId("jobRequirements");
        requirements.setPlaceholder(new Label("Choose Analyze to read this job's requirements."));
        TextArea description = new TextArea();
        description.setId("jobText");
        description.setEditable(false);
        description.setWrapText(true);
        TextAreas.tabMovesFocus(description);
        model.selected().addListener((observable, old, row) -> {
            requirements.getItems().setAll(row == null ? List.of() : row.details());
            description.setText(row == null ? "" : row.job().description());
        });
        HBox.setHgrow(requirements, Priority.ALWAYS);
        HBox.setHgrow(description, Priority.ALWAYS);
        HBox details = new HBox(8, requirements, description);
        details.setPrefHeight(190);
        details.setMinHeight(120);
        details.visibleProperty().bind(model.selected().isNotNull());
        details.managedProperty().bind(details.visibleProperty());
        return new VBox(6, new HBox(8, analyze, progress, message), details);
    }

    /** Add, permit and remove sources. Permission is the user's own reading of the site's terms (SRS-14). */
    private static Parent sourcePanel(SourcesViewModel model) {
        ComboBox<SourceKind> kind = new ComboBox<>();
        kind.setId("sourceKind");
        kind.getItems().setAll(SourceKind.values());
        kind.setConverter(new StringConverter<>() {
            @Override
            public String toString(SourceKind value) {
                return value == null ? "" : SourceRow.kindLabel(value);
            }

            @Override
            public SourceKind fromString(String text) {
                return null;
            }
        });
        kind.valueProperty().bindBidirectional(model.kind());
        CheckBox permitted = new CheckBox("Its terms allow automated access");
        permitted.setId("sourcePermitted");
        permitted.selectedProperty().bindBidirectional(model.permitted());
        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(6);
        row(form, 0, "Name", field("sourceName", "Example RSS", model.name()));
        row(form, 1, "Kind", kind);
        row(form, 2, "Address", field("sourceUrl", "https://", model.url()));
        row(form, 3, "Seconds between requests", field("sourceInterval", "5", model.interval()));
        form.add(permitted, 1, 4);

        ListView<SourceRow> list = new ListView<>(model.sources());
        list.setId("sourceList");
        list.setPrefHeight(110);
        list.getSelectionModel().selectedItemProperty().addListener((observable, old, row) -> model.selected().set(row));
        model.selected().addListener((observable, old, row) -> {
            if (row == null) {
                list.getSelectionModel().clearSelection();
            } else if (row != list.getSelectionModel().getSelectedItem()) {
                list.getSelectionModel().select(row);
            }
        });
        Button toggle = button("toggleSourcePermitted", "Mark permitted", model::togglePermitted);
        toggle.textProperty().bind(model.permitLabel());
        toggle.disableProperty().bind(model.selected().isNull());
        Button remove = button("removeSource", "Remove source", model::remove);
        remove.disableProperty().bind(model.selected().isNull());
        VBox panel = new VBox(6, form, new HBox(8, button("addSource", "Add source", model::add)), list,
                new HBox(8, toggle, remove),
                new Label("Only sources marked permitted are fetched. Check each site's terms first."));
        panel.setId("sourcePanel");
        return panel;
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
