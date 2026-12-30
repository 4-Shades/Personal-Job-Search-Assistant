package jobassistant.ui;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import java.util.Set;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.llm.OllamaDraftWriter;
import jobassistant.infra.llm.OllamaRequirementReader;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.ExtractionReplies;
import jobassistant.testfixtures.ScriptedChatModel;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.wiring.AnalysisAdapters;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** Wiring: paste a job, analyze it with a scripted model, and read the result, by keyboard (SRS-21, SRS-72). */
@Tag("ui")
@Tag("SRS-21")
@Tag("SRS-31")
@Tag("SRS-70")
@Tag("SRS-72")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Analyzing a job by keyboard")
class AnalyzeJobFlowTest {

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

    @Test
    @DisplayName("the requirements are shown and are still there after the vault is reopened")
    void analyze(FxRobot robot) {
        Path data = root.resolve("data");
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                session.evidence().save(anEvidence().skill("Java").build());
                session.evidence().save(anEvidence().inferred().skill("Spring Boot").build());
            });
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        var chat = ScriptedChatModel.replying(ExtractionReplies.PROSE, ExtractionReplies.VALID);
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready()).withAnalysis(
                new AnalysisAdapters(new OllamaRequirementReader(settings -> chat),
                        new OllamaDraftWriter(settings -> chat), Set.of(), Runnable::run));
        robot.interact(() -> new JobAssistantApp().start(stage, wiring));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT, 2);
        Keys.tabTo(robot, stage, "#pasteJob");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
        robot.interact(() -> robot.lookup("#jobDescription").queryAs(TextArea.class)
                .setText(ExtractionReplies.DESCRIPTION));
        Keys.tabTo(robot, stage, "#jobUrl");
        robot.write("https://jobs.example.com/123");
        Keys.tabTo(robot, stage, "#saveJob");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
        assertThat(robot.lookup("#jobText").queryAs(TextArea.class).getText())
                .isEqualTo(ExtractionReplies.DESCRIPTION.strip());

        Keys.tabTo(robot, stage, "#analyzeJob");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();

        assertThat(robot.lookup("#analysisMessage").queryAs(Label.class).getText()).endsWith("5 requirements.");
        Keys.tabTo(robot, stage, "#jobRequirements");
        assertThat(robot.lookup("#jobRequirements").queryListView().getItems().stream().map(Object::toString))
                .contains("Required technology: Java 17 - Partial", "    Evidence: Java (Entered by user)",
                        "Required technology: Spring Boot - Missing", "Preferred technology: Kubernetes - Missing",
                        "Minimum experience: 2 years", "Work arrangement: Hybrid", "Deadline: 2027-01-31");
        assertThat(chat.requests()).hasSize(2);
        robot.interact(stage::close);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            Job job = session.transactions().inTransaction(session.jobs()::findAll).getFirst();
            assertThat(job.analysisState()).isEqualTo(AnalysisState.ANALYZED);
            assertThat(job.requirements()).hasSize(5);
        }
    }
}
