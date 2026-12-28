package jobassistant.ui.setup;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

/** The Ollama address and model, the last check, and the steps to fix it. Ids start with the given prefix. */
public final class OllamaCheckView {

    private OllamaCheckView() {
    }

    /** The status alone: summary and steps. */
    public static VBox status(OllamaCheckViewModel model, String idPrefix) {
        Label summary = new Label();
        summary.setId(idPrefix + "Summary");
        summary.setWrapText(true);
        summary.textProperty().bind(model.summary());

        ListView<String> steps = new ListView<>(model.steps());
        steps.setId(idPrefix + "Steps");
        steps.setPrefHeight(110);
        steps.visibleProperty().bind(model.ready().not());
        steps.managedProperty().bind(steps.visibleProperty());

        VBox box = new VBox(6, summary, steps);
        box.setPadding(new Insets(8));
        return box;
    }

    /** The settings: address and model fields with a check button. */
    public static GridPane settings(OllamaCheckViewModel model, String idPrefix, String checkLabel) {
        TextField address = new TextField();
        address.setId(idPrefix + "Address");
        address.textProperty().bindBidirectional(model.address());
        TextField name = new TextField();
        name.setId(idPrefix + "Model");
        name.textProperty().bindBidirectional(model.model());
        Button check = new Button(checkLabel);
        check.setId(idPrefix + "Check");
        check.disableProperty().bind(model.checking());
        check.setOnAction(event -> model.check());

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(6);
        grid.setPadding(new Insets(8));
        grid.addRow(0, new Label("Ollama address"), address);
        grid.addRow(1, new Label("Model"), name);
        grid.add(check, 1, 2);
        return grid;
    }
}
