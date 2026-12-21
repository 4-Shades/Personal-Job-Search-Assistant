package jobassistant;

import javafx.application.Application;
import jobassistant.ui.JobAssistantApp;

/**
 * Entry point.
 *
 * <p>Kept separate from the JavaFX {@link Application} subclass so the application
 * can start from the class path, and so the headless run (SRS-62, phase 22) can be
 * added here without starting the JavaFX toolkit.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        Application.launch(JobAssistantApp.class, args);
    }
}
