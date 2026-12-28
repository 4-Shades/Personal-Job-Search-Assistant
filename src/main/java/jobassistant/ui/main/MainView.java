package jobassistant.ui.main;

import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import jobassistant.ui.setup.OllamaCheckView;

/** The main window: the Ollama banner on top, then the views added from phase 9. */
public final class MainView {

    private final BorderPane root = new BorderPane();

    public MainView(MainViewModel model) {
        VBox banner = OllamaCheckView.status(model.ollama(), "banner");
        // Always shown, so the user can see that Ollama is ready too; the colour says which.
        banner.styleProperty().bind(javafx.beans.binding.Bindings.when(model.ollama().ready())
                .then("-fx-background-color: #dff6dd;")
                .otherwise("-fx-background-color: #fff4ce;"));

        TitledPane settings = new TitledPane("Ollama settings",
                OllamaCheckView.settings(model.ollama(), "settings", "Save and check"));
        settings.setId("ollamaSettings");
        settings.setExpanded(false);

        Label folder = new Label(model.folderText());
        folder.setId("vaultFolder");
        Label placeholder = new Label("Jobs, evidence and your profile will appear here.");
        placeholder.setId("placeholder");

        VBox centre = new VBox(10, folder, placeholder, settings);
        centre.setPadding(new Insets(12));
        root.setTop(banner);
        root.setCenter(centre);
    }

    public Parent root() {
        return root;
    }
}
