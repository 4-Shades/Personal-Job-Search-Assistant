package jobassistant.ui;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.Weights;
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

/** Wiring: read why a job has its score, correct it, filter the list and change the weights, by keyboard. */
@Tag("ui")
@Tag("SRS-1")
@Tag("SRS-24")
@Tag("SRS-29")
@Tag("SRS-32")
@Tag("SRS-33")
@Tag("SRS-69")
@Tag("SRS-72")
@Tag("V2")
@Tag("V7")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Ranked and explained jobs by keyboard")
class MatchingFlowTest {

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

    private static List<String> column(FxRobot robot, java.util.function.Function<JobRow, String> value) {
        TableView<JobRow> table = robot.lookup("#jobTable").queryTableView();
        return table.getItems().stream().map(value).toList();
    }

    private static List<String> details(FxRobot robot) {
        return robot.lookup("#jobRequirements").queryListView().getItems().stream().map(Object::toString).toList();
    }

    private static String text(FxRobot robot, String id) {
        return robot.lookup(id).queryAs(Label.class).getText();
    }

    private void type(FxRobot robot, String id, String text) {
        Keys.tabTo(robot, stage, id);
        robot.interact(() -> robot.lookup(id).queryAs(TextField.class).selectAll());
        robot.write(text);
        waitForFxEvents();
    }

    private void press(FxRobot robot, String id) {
        Keys.tabTo(robot, stage, id);
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
    }

    @Test
    @DisplayName("the score follows a corrected requirement and new weights, and both survive a restart")
    void explainCorrectFilterReweigh(FxRobot robot) {
        Path data = root.resolve("data");
        JobRequirement aws = JobRequirement.required(RequirementCategory.QUALIFICATION, "AWS Certified Developer");
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                session.evidence().save(anEvidence().skill("Java").build());
                session.jobs().save(aJob().title("Web Developer").build().withRequirements(List.of(aws,
                        JobRequirement.required(RequirementCategory.TECHNOLOGY, "Javascript")),
                        AnalysisState.ANALYZED));
                session.jobs().save(aJob().title("Java Developer").company("Other Co").build().withRequirements(
                        List.of(JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java")),
                        AnalysisState.ANALYZED));
            });
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        robot.interact(() -> new JobAssistantApp().start(stage, TestWiring.in(root, StubOllamaHealth.ready())));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT, 2);
        waitForFxEvents();

        assertThat(column(robot, JobRow::title)).containsExactly("Java Developer", "Web Developer");
        assertThat(column(robot, JobRow::missing)).containsExactly("", "Missing required: 2");
        assertThat(column(robot, JobRow::score)).containsExactly("62.5", "0.0");

        Keys.tabTo(robot, stage, "#jobTable");
        robot.type(KeyCode.HOME).type(KeyCode.DOWN);
        waitForFxEvents();
        assertThat(details(robot)).startsWith("Missing required qualification: AWS Certified Developer",
                "Missing required technology: Javascript", "Score: 0.0 of 100",
                "Skills (S): Excluded: not stated in job")
                .contains("Technology (T): value 0.00 x weight 0.4167 = 0.0 points");

        Keys.tabTo(robot, stage, "#jobRequirements");
        robot.type(KeyCode.HOME).type(KeyCode.DOWN);
        type(robot, "#requirementText", "Java");
        press(robot, "#saveRequirement");
        assertThat(text(robot, "#requirementMessage")).isEqualTo("Saved. The score is calculated again.");
        assertThat(details(robot)).contains("Required technology: Java - Strong", "    Evidence: Java (Entered by user)");
        assertThat(column(robot, JobRow::score)).containsExactly("62.5", "41.7");

        type(robot, "#minimumScore", "60");
        assertThat(column(robot, JobRow::title)).containsExactly("Java Developer");
        assertThat(text(robot, "#filterMessage")).isEqualTo("Showing 1 of 2 jobs.");
        press(robot, "#clearFilters");
        assertThat(column(robot, JobRow::title)).hasSize(2);

        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT, 3);
        waitForFxEvents();
        type(robot, "#weightT", "0.35");
        assertThat(text(robot, "#weightsTotal")).isEqualTo("Total: 1.10. The weights must total 1.00.");
        press(robot, "#saveWeights");
        assertThat(text(robot, "#weightsMessage")).isEqualTo("The weights total 1.10 and must total 1.00");
        type(robot, "#weightP", "0.05");
        press(robot, "#saveWeights");
        assertThat(text(robot, "#weightsMessage")).startsWith("Weights saved.");
        assertThat(column(robot, JobRow::score)).containsExactly("87.5", "58.3");

        robot.interact(stage::close);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                assertThat(session.settings().weights()).isEqualTo(Weights.of(0.30, 0.35, 0.20, 0.05, 0.10));
                assertThat(session.jobs().findAll()).filteredOn(job -> job.requirements().contains(aws)).first()
                        .satisfies(job -> assertThat(job.requirements()).containsExactly(aws,
                                JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java")));
            });
        }
    }
}
