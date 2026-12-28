package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import javafx.stage.Stage;
import jobassistant.testfixtures.StubOllamaHealth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/**
 * Phase 0 slice 0.3 / implementation phase 1: a window opens and closes.
 */
@Tag("ui")
@ExtendWith(ApplicationExtension.class)
@DisplayName("JavaFX smoke test")
class JavaFxSmokeTest {

    private Stage stage;

    @TempDir
    static Path root;

    @Start
    void start(Stage stage) {
        this.stage = stage;
        new JobAssistantApp().start(stage, TestWiring.in(root, StubOllamaHealth.ready()));
    }

    @Test
    @DisplayName("the main window opens with the application title")
    void windowOpens() {
        assertThat(stage.isShowing()).isTrue();
        assertThat(stage.getTitle()).isEqualTo(JobAssistantApp.TITLE);
    }

    @Test
    @DisplayName("the main window closes")
    void windowCloses(FxRobot robot) {
        robot.interact(stage::close);

        assertThat(stage.isShowing()).isFalse();
    }
}
