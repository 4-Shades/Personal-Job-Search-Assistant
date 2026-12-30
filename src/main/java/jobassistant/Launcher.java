package jobassistant;

import java.util.List;
import javafx.application.Application;
import jobassistant.headless.HeadlessApp;
import jobassistant.ui.JobAssistantApp;

/**
 * Entry point.
 *
 * <p>Kept separate from the JavaFX {@link Application} subclass so the application
 * can start from the class path, and so {@value HeadlessApp#FLAG} (SRS-62) starts no
 * JavaFX toolkit.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        if (List.of(args).contains(HeadlessApp.FLAG)) {
            // Ends threads that would otherwise keep the process alive.
            System.exit(HeadlessApp.run());
        }
        Application.launch(JobAssistantApp.class, args);
        // The tray icon has threads of its own that would keep the process alive.
        System.exit(0);
    }
}
