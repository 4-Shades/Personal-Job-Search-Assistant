package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.stage.Stage;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** Wiring only (TDD.md section 9): the screens drive the use cases from first run to unlock. */
@Tag("ui")
@Tag("SRS-57")
@Tag("V14")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Application flow")
class AppFlowTest {

    @TempDir
    Path root;

    private Stage stage;

    @Start
    void start(Stage stage) {
        this.stage = stage;
    }

    @AfterEach
    void closeWindow(FxRobot robot) {
        robot.interact(stage::close);
    }

    private void launch(StubOllamaHealth health, FxRobot robot) {
        robot.interact(() -> new JobAssistantApp().start(stage, TestWiring.in(root, health)));
        waitForFxEvents();
    }

    private static String text(FxRobot robot, String id) {
        return robot.lookup(id).queryAs(Label.class).getText();
    }

    @Test
    @DisplayName("first run with Ollama down: setup shows the steps, still creates the vault, and the banner shows them")
    void firstRunWithoutOllama(FxRobot robot) {
        launch(StubOllamaHealth.unreachable(), robot);

        assertThat(text(robot, "#ollamaSummary")).startsWith("Ollama cannot be reached");
        assertThat(robot.lookup("#ollamaSteps").queryAs(ListView.class).getItems()).isNotEmpty();
        robot.clickOn("#next");
        robot.clickOn("#next");
        assertThat(text(robot, "#noRecoveryWarning")).contains("cannot be recovered");
        robot.interact(() -> {
            robot.lookup("#passphrase").queryAs(PasswordField.class).setText(VaultFixture.PASSPHRASE);
            robot.lookup("#confirmation").queryAs(PasswordField.class).setText(VaultFixture.PASSPHRASE);
        });
        robot.clickOn("#understood");
        robot.clickOn("#finish");
        waitForFxEvents();

        assertThat(H2Vault.exists(root.resolve("data"))).isTrue();
        assertThat(new PropertiesAppConfigStore(root.resolve("config")).dataFolder())
                .hasValue(root.resolve("data").toAbsolutePath());
        assertThat(text(robot, "#bannerSummary")).startsWith("Ollama cannot be reached");
    }

    @Test
    @Tag("SRS-58")
    @DisplayName("next start: the unlock screen refuses a wrong passphrase and opens with the right one")
    void unlockAfterSetup(FxRobot robot) {
        H2Vault.create(root.resolve("data"), VaultFixture.PASSPHRASE.toCharArray(), VaultFixture.settings()).close();
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(root.resolve("data"));
        launch(StubOllamaHealth.ready(), robot);

        robot.interact(() -> robot.lookup("#unlockPassphrase").queryAs(PasswordField.class).setText("wrong horse"));
        robot.clickOn("#unlock");
        waitForFxEvents();
        assertThat(text(robot, "#unlockError")).isEqualTo("The passphrase is wrong");
        assertThat(robot.lookup("#unlockPassphrase").queryAs(PasswordField.class).getText()).isEmpty();

        robot.interact(() -> robot.lookup("#unlockPassphrase").queryAs(PasswordField.class)
                .setText(VaultFixture.PASSPHRASE));
        robot.clickOn("#unlock");
        waitForFxEvents();
        assertThat(text(robot, "#bannerSummary")).startsWith("Ollama is running");
    }
}
