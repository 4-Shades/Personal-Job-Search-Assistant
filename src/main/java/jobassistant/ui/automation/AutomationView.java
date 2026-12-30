package jobassistant.ui.automation;

import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import jobassistant.app.workflow.Workflows;

/** The Automation tab. All decisions are in {@link AutomationViewModel}. */
public final class AutomationView {

    private final VBox root;

    public AutomationView(AutomationViewModel model) {
        GridPane schedules = new GridPane();
        schedules.setHgap(8);
        schedules.setVgap(6);
        for (ScheduleForm form : model.schedules()) {
            String name = form.workflow().name().charAt(0) + form.workflow().name().substring(1).toLowerCase(
                    java.util.Locale.ROOT);
            CheckBox enabled = new CheckBox(form.workflow().label() + " every");
            enabled.setId("schedule" + name);
            enabled.selectedProperty().bindBidirectional(form.enabled());
            TextField every = new TextField();
            every.setId("every" + name);
            every.setPrefColumnCount(4);
            every.setAccessibleText("Time between runs of " + form.workflow().label());
            every.textProperty().bindBidirectional(form.every());
            ComboBox<ScheduleForm.Unit> unit = new ComboBox<>();
            unit.getItems().setAll(ScheduleForm.Unit.values());
            unit.setId("unit" + name);
            unit.valueProperty().bindBidirectional(form.unit());
            Label next = new Label();
            next.setId("next" + name);
            next.textProperty().bind(form.next());
            schedules.addRow(schedules.getRowCount(), enabled, every, unit,
                    button("run" + name, "Run now", () -> model.runNow(form.workflow())), next);
        }
        Label about = new Label("Runs start while the application is open, or when it is started with --headless."
                + " Missed runs are made up for by one run."
                + " Documents are drafted for up to " + Workflows.DOCUMENTS_PER_RUN + " jobs per run that score "
                + (int) Workflows.DOCUMENTS_FROM_SCORE + " or more and have none yet. Nothing is ever sent.");
        about.setWrapText(true);
        about.setMinHeight(Region.USE_PREF_SIZE);
        Label message = new Label();
        message.setId("automationMessage");
        message.setWrapText(true);
        message.textProperty().bind(model.message());

        Label skipped = new Label();
        skipped.setId("skippedRuns");
        skipped.setWrapText(true);
        skipped.setMinHeight(Region.USE_PREF_SIZE);
        skipped.textProperty().bind(model.skipped());
        skipped.visibleProperty().bind(model.skipped().isNotEmpty());
        skipped.managedProperty().bind(skipped.visibleProperty());

        TableView<RunRow> runs = new TableView<>(model.runs());
        runs.setId("runs");
        runs.setPlaceholder(new Label("No runs yet."));
        runs.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        runs.getColumns().add(column("Started", RunRow::started, 125));
        runs.getColumns().add(column("Workflow", RunRow::workflow, 165));
        runs.getColumns().add(column("Started by", RunRow::startedBy, 85));
        runs.getColumns().add(column("State", RunRow::state, 80));
        runs.getColumns().add(column("Result", RunRow::message, 500));
        runs.getSelectionModel().selectedItemProperty().addListener((observable, old, row) -> {
            if (row != null) {
                model.selected().set(row);
            }
        });
        model.selected().addListener((observable, old, row) -> {
            if (row == null) {
                runs.getSelectionModel().clearSelection();
            } else if (row != runs.getSelectionModel().getSelectedItem()) {
                runs.getSelectionModel().select(row);
            }
        });
        VBox.setVgrow(runs, Priority.ALWAYS);
        Label result = new Label();
        result.setId("runResult");
        result.setWrapText(true);
        result.setMinHeight(Region.USE_PREF_SIZE);
        model.selected().addListener((observable, old, row) -> result.setText(row == null ? "" : row.message()));
        Button retry = button("retryRun", "Retry the selected run", model::retry);
        retry.disableProperty().bind(model.canRetry().not());

        root = new VBox(8, about, schedules, new HBox(8, button("saveSchedules", "Save schedules", model::save), message),
                skipped, runs, result, retry);
        root.setPadding(new Insets(12));
    }

    public Parent root() {
        return root;
    }

    /** The notice of a failed run, shown above the tabs until it is dismissed. */
    public static Parent notice(AutomationViewModel model, Runnable show) {
        Label text = new Label();
        text.setId("runNotice");
        text.setWrapText(true);
        text.textProperty().bind(model.notice());
        HBox.setHgrow(text, Priority.ALWAYS);
        text.setMaxWidth(Double.MAX_VALUE);
        HBox bar = new HBox(8, text, button("showRuns", "Show runs", () -> {
            model.selectFailed();
            show.run();
        }),
                button("dismissNotice", "Dismiss", model::dismissNotice));
        bar.getChildren().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .forEach(button -> button.setMinWidth(Region.USE_PREF_SIZE));
        bar.setPadding(new Insets(8));
        bar.setStyle("-fx-background-color: #fde7e9;");
        bar.visibleProperty().bind(model.notice().isNotEmpty());
        bar.managedProperty().bind(bar.visibleProperty());
        return bar;
    }

    private static TableColumn<RunRow, String> column(String title, Function<RunRow, String> value, double width) {
        TableColumn<RunRow, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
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
}
