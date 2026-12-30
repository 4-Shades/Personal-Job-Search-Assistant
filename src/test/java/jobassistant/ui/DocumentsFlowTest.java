package jobassistant.ui;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.profile.Employment;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.llm.OllamaDraftWriter;
import jobassistant.infra.llm.OllamaRequirementReader;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.ScriptedChatModel;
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

/** Wiring: generate documents for a job and read both, by keyboard, against a real vault. */
@Tag("ui")
@Tag("SRS-34")
@Tag("SRS-35")
@Tag("SRS-37")
@Tag("SRS-44")
@Tag("SRS-72")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Generated documents by keyboard")
class DocumentsFlowTest {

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

    private static List<String> items(FxRobot robot, String id) {
        return robot.lookup(id).queryListView().getItems().stream().map(Object::toString).toList();
    }

    private static String text(FxRobot robot, String id) {
        return robot.lookup(id).queryAs(Label.class).getText();
    }

    @Test
    @DisplayName("a resume and cover letter are generated, shown and kept in the vault")
    void generate(FxRobot robot) {
        Path data = root.resolve("data");
        Job job = aJob().title("Backend Developer").company("Example Co").build().withRequirements(
                List.of(JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java")), AnalysisState.ANALYZED);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                session.evidence().save(anEvidence().project("Inventory service in Java").build());
                session.profile().save(aProfile().employment(Employment.between("Acme Corp", "Junior Developer",
                        YearMonth.of(2025, 6), YearMonth.of(2026, 3))).build());
                session.jobs().save(job);
            });
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        var chat = ScriptedChatModel.replying(
                "{\"sentences\":[{\"facts\":[1],\"text\":\"Built an inventory service in Java\"}]}",
                "{\"sentences\":[{\"facts\":[1],\"text\":\"I built an inventory service in Java.\"}]}");
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready()).withAnalysis(
                new AnalysisAdapters(new OllamaRequirementReader(settings -> chat),
                        new OllamaDraftWriter(settings -> chat), Set.of("Java"), Runnable::run));
        robot.interact(() -> new JobAssistantApp().start(stage, wiring));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT, 2);
        Keys.tabTo(robot, stage, "#jobTable");
        robot.type(KeyCode.HOME);
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT);
        waitForFxEvents();
        assertThat(text(robot, "#documentJob")).isEqualTo("Backend Developer at Example Co");

        Keys.tabTo(robot, stage, "#generateDocuments");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();

        assertThat(text(robot, "#documentMessage")).isEqualTo("Saved a resume and a cover letter.");
        assertThat(items(robot, "#documentLines")).containsExactly("Experience", "Acme Corp", "Junior Developer",
                "Jun 2025 – Mar 2026", "Projects", "- Built an inventory service in Java");
        assertThat(chat.requests().toString()).doesNotContain("Acme Corp", "Junior Developer", job.description());

        Keys.tabTo(robot, stage, "#documentVersions");
        robot.type(KeyCode.HOME);
        waitForFxEvents();
        assertThat(items(robot, "#documentLines")).contains("I built an inventory service in Java.")
                .anyMatch(line -> line.startsWith("I am applying for the position of Backend Developer at Example Co."));
        assertThat(text(robot, "#documentCheck")).isEqualTo("Every claim is supported by Verified evidence.");
        robot.interact(stage::close);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            assertThat(session.transactions().inTransaction(() -> session.documentVersions().findByJob(job.id())))
                    .hasSize(2);
        }
    }
}
