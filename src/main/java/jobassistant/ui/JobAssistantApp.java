package jobassistant.ui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * JavaFX application shell. Views (SRS-1) are added from phase 8 onward.
 */
public class JobAssistantApp extends Application {

    public static final String TITLE = "Personal Job Search Assistant";

    static final double WIDTH = 1024;
    static final double HEIGHT = 720;

    @Override
    public void start(Stage stage) {
        var placeholder = new Label(TITLE);
        placeholder.setId("placeholder");

        stage.setTitle(TITLE);
        stage.setScene(new Scene(new StackPane(placeholder), WIDTH, HEIGHT));
        stage.show();
    }
}
