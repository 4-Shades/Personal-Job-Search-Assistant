package jobassistant.ui;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Employment;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.llm.OllamaDraftWriter;
import jobassistant.infra.llm.OllamaRequirementReader;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.ScriptedChatModel;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.ui.document.ReviewLine;
import jobassistant.wiring.AnalysisAdapters;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** Wiring: generate documents for a job, review, edit and export the resume, by keyboard, against a real vault. */
@Tag("ui")
@Tag("SRS-34")
@Tag("SRS-35")
@Tag("SRS-37")
@Tag("SRS-1")
@Tag("SRS-39")
@Tag("SRS-40")
@Tag("SRS-41")
@Tag("SRS-42")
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

    private static List<ReviewLine> lines(FxRobot robot) {
        TableView<ReviewLine> table = robot.lookup("#documentLines").queryTableView();
        return List.copyOf(table.getItems());
    }

    private void press(FxRobot robot, String id) {
        Keys.tabTo(robot, stage, id);
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
    }

    private void editSelected(FxRobot robot, String text) {
        Keys.tabTo(robot, stage, "#claimText");
        robot.interact(() -> robot.lookup("#claimText").queryAs(TextArea.class).selectAll());
        robot.write(text);
        press(robot, "#applyClaim");
    }

    private static String text(FxRobot robot, String id) {
        return robot.lookup(id).queryAs(Label.class).getText();
    }

    @Test
    @DisplayName("a resume is generated, an unsupported edit blocks its export, and the corrected version is exported")
    void generateReviewExport(FxRobot robot) throws IOException {
        Path data = root.resolve("data");
        Job job = aJob().title("Backend Developer").company("Example Co").build().withRequirements(
                List.of(JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java")), AnalysisState.ANALYZED);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                session.evidence().save(anEvidence().project("Inventory service in Java").build());
                session.profile().save(aProfile().employment(Employment.between("Acme Corp", "Junior Developer",
                        YearMonth.of(2025, 6), YearMonth.of(2026, 3))).build());
                session.profile().saveContact(new ContactDetails("Juan Dela Cruz", "juan@example.com", "", ""));
                session.jobs().save(job);
            });
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        var chat = ScriptedChatModel.replying(
                "{\"sentences\":[{\"facts\":[1],\"text\":\"Built an inventory service in Java\"}]}",
                "{\"sentences\":[{\"facts\":[1],\"text\":\"I built an inventory service in Java.\"}]}");
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready()).withAnalysis(
                new AnalysisAdapters(new OllamaRequirementReader(settings -> chat),
                        new OllamaDraftWriter(settings -> chat), Set.of("Java"), Runnable::run))
                .withSavePicker((owner, name) -> Optional.of(root.resolve(name)));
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
        assertThat(lines(robot)).extracting(ReviewLine::text).containsExactly("Juan Dela Cruz", "juan@example.com",
                "Experience", "Acme Corp", "Junior Developer", "Jun 2025 – Mar 2026", "Projects",
                "Built an inventory service in Java");
        assertThat(lines(robot).getLast().evidence()).isEqualTo("Inventory service in Java (Entered by user, Verified)");
        assertThat(chat.requests().toString()).doesNotContain("Acme Corp", "Junior Developer", "Dela Cruz",
                job.description());

        Keys.tabTo(robot, stage, "#documentLines");
        robot.type(KeyCode.END);
        waitForFxEvents();
        editSelected(robot, "Led a team of 12 engineers");
        assertThat(lines(robot).getLast().check()).startsWith("Not supported: ");
        assertThat(robot.lookup("#exportDocument").queryButton().isDisabled()).isTrue();

        editSelected(robot, "Built the inventory service in Java");
        assertThat(lines(robot).getLast().check()).isEqualTo("Supported");
        press(robot, "#saveDocument");
        assertThat(text(robot, "#reviewMessage")).isEqualTo("Saved as version 2.");
        press(robot, "#exportDocument");

        Path file = root.resolve("Resume - Backend Developer at Example Co.docx");
        assertThat(text(robot, "#reviewMessage")).isEqualTo("Exported to " + file + ".");
        try (var document = new XWPFDocument(Files.newInputStream(file))) {
            assertThat(document.getParagraphs().stream().map(XWPFParagraph::getText))
                    .containsExactlyElementsOf(lines(robot).stream().map(ReviewLine::text).toList());
        }

        Keys.tabTo(robot, stage, "#documentVersions");
        robot.type(KeyCode.HOME).type(KeyCode.DOWN);
        waitForFxEvents();
        assertThat(lines(robot)).extracting(ReviewLine::text).contains("I built an inventory service in Java.")
                .anyMatch(line -> line.startsWith("I am applying for the position of Backend Developer at Example Co."));
        robot.interact(stage::close);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            assertThat(session.transactions().inTransaction(() -> session.documentVersions().findByJob(job.id())))
                    .hasSize(3);
        }
    }
}
