package jobassistant.ui.jobs;

import java.util.Comparator;
import java.util.Locale;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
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
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;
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

        // Unsorted, the rows stay in the model's order, by score. A clicked column sorts them its way.
        SortedList<JobRow> sorted = new SortedList<>(model.rows());
        TableView<JobRow> table = new TableView<>(sorted);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setId("jobTable");
        table.setPrefHeight(200);
        table.setMinHeight(110);
        table.setPlaceholder(new Label("No jobs to show. Paste one, or clear the filters."));
        TableColumn<JobRow, String> score = column("Score", JobRow::score, 80);
        score.setComparator(Comparator.comparingDouble(JobsView::sortable));
        table.getColumns().add(score);
        table.getColumns().add(column("Title", JobRow::title, 200));
        table.getColumns().add(column("Missing required", JobRow::missing, 130));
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
                model.select(row);
            }
        });
        model.selected().addListener((observable, old, row) -> showSelection(table, row));
        model.timesShown().addListener((observable, old, times) -> showSelection(table, model.selected().get()));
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
                new HBox(8, message), pasteForm, filters(model), table, review, analysisPanel(model));
        root.setPadding(new Insets(12));
    }

    public Parent root() {
        return root;
    }

    private static void showSelection(TableView<JobRow> table, JobRow row) {
        if (row == null) {
            table.getSelectionModel().clearSelection();
        } else if (row != table.getSelectionModel().getSelectedItem()) {
            table.getSelectionModel().select(row);
            table.scrollTo(row);
        }
    }

    private static double sortable(String score) {
        try {
            return Double.parseDouble(score);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Score, location and deadline filters (SRS-33), and the progress of scoring (SRS-70). */
    private static Parent filters(JobsViewModel model) {
        TextField minimum = field("minimumScore", "0 to 100", model.minimumScore());
        minimum.setPrefColumnCount(5);
        TextField place = field("locationFilter", "Any", model.locationFilter());
        place.setPrefColumnCount(10);
        TextField before = field("deadlineBefore", "YYYY-MM-DD", model.deadlineBefore());
        before.setPrefColumnCount(8);
        Label found = new Label();
        found.setId("filterMessage");
        found.textProperty().bind(model.filterMessage());
        Label scoring = new Label("Scoring jobs...");
        scoring.setId("scoringProgress");
        shownWhen(scoring, model.scoring());
        Label failed = new Label("The jobs could not be scored.");
        shownWhen(failed, model.scoringFailed());
        Button retry = button("retryScoring", "Try again", model::rescore);
        shownWhen(retry, model.scoringFailed());
        HBox filters = new HBox(8, caption("Minimum score", minimum), minimum, caption("Location", place), place,
                caption("Deadline before", before), before,
                button("clearFilters", "Clear filters", model::clearFilters), found, scoring, failed, retry);
        filters.setAlignment(Pos.CENTER_LEFT);
        return filters;
    }

    /** Corrects the requirement chosen in the match details, or adds one (SRS-24). */
    private static Parent editor(JobsViewModel model) {
        RequirementEditor editor = model.editor();
        ComboBox<RequirementCategory> category = choice("requirementCategory", RequirementCategory.values(),
                value -> value.name().charAt(0) + value.name().substring(1).toLowerCase(Locale.ROOT));
        category.valueProperty().bindBidirectional(editor.category());
        CheckBox required = new CheckBox("Required");
        required.setId("requirementRequired");
        required.selectedProperty().bindBidirectional(editor.required());
        TextField text = field("requirementText", "Select a line above to correct it, or type a new one", editor.text());
        HBox.setHgrow(text, Priority.ALWAYS);
        Button save = button("saveRequirement", "Save change", editor::saveChange);
        save.disableProperty().bind(editor.canChange().not());
        Button remove = button("removeRequirement", "Remove", editor::remove);
        remove.disableProperty().bind(editor.canChange().not());
        HBox requirement = new HBox(8, caption("Requirement", text), category, required, text, save,
                button("addRequirement", "Add", editor::add), remove);
        requirement.setAlignment(Pos.CENTER_LEFT);

        TextField years = field("statedYears", "", editor.years());
        years.setPrefColumnCount(3);
        ComboBox<WorkArrangement> arrangement = choice("statedArrangement", WorkArrangement.values(),
                WorkArrangement::label);
        arrangement.valueProperty().bindBidirectional(editor.arrangement());
        TextField deadline = field("statedDeadline", "YYYY-MM-DD", editor.deadline());
        deadline.setPrefColumnCount(8);
        Label message = new Label();
        message.setId("requirementMessage");
        message.textProperty().bind(editor.message());
        HBox stated = new HBox(8, caption("Minimum years", years), years, caption("Work arrangement", arrangement),
                arrangement, caption("Deadline", deadline), deadline,
                button("saveStated", "Save these", editor::saveStated), message);
        stated.setAlignment(Pos.CENTER_LEFT);
        VBox form = new VBox(6, requirement, stated);
        // A running analysis would replace a correction made meanwhile.
        form.disableProperty().bind(model.analyzing());
        return form;
    }

    private static <T> ComboBox<T> choice(String id, T[] values, Function<T, String> label) {
        ComboBox<T> choice = new ComboBox<>();
        choice.setId(id);
        choice.getItems().setAll(values);
        choice.setConverter(new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : label.apply(value);
            }

            @Override
            public T fromString(String text) {
                return null;
            }
        });
        return choice;
    }

    private static Label caption(String text, Node field) {
        Label label = new Label(text);
        label.setLabelFor(field);
        return label;
    }

    private static void shownWhen(Node node, ObservableValue<Boolean> shown) {
        node.visibleProperty().bind(shown);
        node.managedProperty().bind(node.visibleProperty());
    }

    /**
     * The selected job's match details beside its description. Both are plain text controls, so nothing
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

        Button replace = button("replaceYes", "Analyze again", model::confirmReplace);
        HBox ask = new HBox(8, new Label("Analyzing again replaces the requirements and any corrections you made."),
                replace, button("replaceNo", "Keep", model::cancelReplace));
        ask.setAlignment(Pos.CENTER_LEFT);
        shownWhen(ask, model.replacePending());
        model.replacePending().addListener((observable, old, pending) -> {
            if (pending) {
                Platform.runLater(replace::requestFocus);
            }
        });

        ListView<DetailLine> requirements = new ListView<>(model.details());
        requirements.getSelectionModel().selectedItemProperty().addListener((observable, old, line) -> {
            if (line != null) {
                model.editor().choose(line);
            }
        });
        requirements.setId("jobRequirements");
        requirements.setPlaceholder(new Label("Choose Analyze to read this job's requirements."));
        TextArea description = new TextArea();
        description.setId("jobText");
        description.setEditable(false);
        description.setWrapText(true);
        TextAreas.tabMovesFocus(description);
        model.selected().addListener((observable, old, row) -> {
            description.setText(row == null ? "" : row.job().description());
        });
        HBox.setHgrow(requirements, Priority.ALWAYS);
        HBox.setHgrow(description, Priority.ALWAYS);
        HBox details = new HBox(8, requirements, description);
        // The details explain the score, so they get more room than the description and the table.
        requirements.setPrefWidth(620);
        description.setPrefWidth(380);
        details.setPrefHeight(320);
        details.setMinHeight(160);
        VBox selected = new VBox(6, details, editor(model));
        shownWhen(selected, model.selected().isNotNull());
        return new VBox(6, new HBox(8, analyze, progress, message), ask, selected);
    }

    /** Add, permit and remove sources. Permission is the user's own reading of the site's terms (SRS-14). */
    private static Parent sourcePanel(SourcesViewModel model) {
        ComboBox<SourceKind> kind = choice("sourceKind", SourceKind.values(), SourceRow::kindLabel);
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

    private static void row(GridPane form, int index, String caption, Node field) {
        form.addRow(index, caption(caption, field), field);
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
