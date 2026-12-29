package jobassistant.ui.matching;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import jobassistant.domain.match.Factor;

/** The weights form in Settings. All decisions are in {@link WeightsViewModel}. */
public final class WeightsView {

    private final VBox root;

    public WeightsView(WeightsViewModel model) {
        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(6);
        for (Factor factor : Factor.values()) {
            TextField field = new TextField();
            field.setId("weight" + factor.code());
            field.setPrefColumnCount(6);
            field.textProperty().bindBidirectional(model.weight(factor));
            Label label = new Label(factor.displayName());
            label.setLabelFor(field);
            grid.addRow(factor.ordinal(), label, field);
        }
        Label total = new Label();
        total.setId("weightsTotal");
        total.textProperty().bind(model.total());
        Button save = new Button("Save weights");
        save.setId("saveWeights");
        save.setOnAction(event -> model.save());
        Button defaults = new Button("Use the defaults");
        defaults.setId("defaultWeights");
        defaults.setOnAction(event -> model.useDefaults());
        Label message = new Label();
        message.setId("weightsMessage");
        message.textProperty().bind(model.message());
        root = new VBox(6, new Label("Match score weights"), grid, total, new HBox(8, save, defaults), message);
    }

    public VBox root() {
        return root;
    }
}
