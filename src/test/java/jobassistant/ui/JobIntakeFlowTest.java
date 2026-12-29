package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.job.Job;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.ui.jobs.JobRow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** Wiring: paste the same job twice and a near-duplicate once, then merge, by keyboard (SRS-13, SRS-18, SRS-19). */
@Tag("ui")
@Tag("SRS-13")
@Tag("SRS-18")
@Tag("SRS-19")
@Tag("SRS-72")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Pasting jobs by keyboard")
class JobIntakeFlowTest {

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

    private void paste(FxRobot robot, String url) {
        Keys.tabTo(robot, stage, "#pasteJob");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#jobUrl");
        robot.write(url);
        Keys.tabTo(robot, stage, "#jobDescription");
        robot.write("Build REST APIs in Java.");
        Keys.tabTo(robot, stage, "#jobTitle");
        robot.write("Java Developer");
        Keys.tabTo(robot, stage, "#jobCompany");
        robot.write("Acme Corp");
        Keys.tabTo(robot, stage, "#jobLocation");
        robot.write("Manila");
        Keys.tabTo(robot, stage, "#saveJob");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
    }

    @SuppressWarnings("unchecked")
    private static List<JobRow> rows(FxRobot robot) {
        return List.copyOf(robot.lookup("#jobTable").queryAs(TableView.class).getItems());
    }

    private static String message(FxRobot robot) {
        return robot.lookup("#jobMessage").queryAs(Label.class).getText();
    }

    @Test
    @DisplayName("the repeat is refused, the near-duplicate is flagged, and Merge leaves one job in the vault")
    void pasteTwiceAndNearDuplicate(FxRobot robot) {
        Path data = root.resolve("data");
        new H2Vaults(VaultFixture.settings()).create(data, VaultFixture.PASSPHRASE.toCharArray()).close();
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready());
        robot.interact(() -> new JobAssistantApp().start(stage, wiring));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT, 2);

        paste(robot, "https://jobs.example.com/123");
        assertThat(message(robot)).isEqualTo("Job saved.");

        paste(robot, "https://jobs.example.com/123/");
        assertThat(message(robot)).startsWith("This job is already saved: Java Developer at Acme Corp");
        assertThat(rows(robot)).hasSize(1);
        Keys.tabTo(robot, stage, "#cancelPaste");
        robot.type(KeyCode.SPACE);

        paste(robot, "https://b.example/9");
        assertThat(rows(robot)).hasSize(2);
        assertThat(rows(robot).get(1).flag()).startsWith("Possible duplicate of Java Developer at Acme Corp");
        Keys.tabTo(robot, stage, "#notDuplicate");
        Keys.tabTo(robot, stage, "#mergeDuplicate");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();

        assertThat(rows(robot)).extracting(JobRow::url).containsExactly("https://jobs.example.com/123");
        robot.interact(stage::close);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            List<Job> jobs = session.transactions().inTransaction(session.jobs()::findAll);
            assertThat(jobs).hasSize(1);
            assertThat(jobs.getFirst().source()).isEqualTo("Manual");
            assertThat(session.transactions().inTransaction(session.duplicates()::mergedIdentities)).hasSize(1);
        }
    }
}
