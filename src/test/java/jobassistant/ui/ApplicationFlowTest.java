package jobassistant.ui;

import static jobassistant.testfixtures.DocumentBuilder.aLetter;
import static jobassistant.testfixtures.DocumentBuilder.aResume;
import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.SubmissionAttempt.State;
import jobassistant.domain.application.SubmissionAttempt;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.document.Section;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.Job;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.FakeDesktop;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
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

/** The phase 24 demo by keyboard, against a real vault: V4 through the interface. */
@Tag("ui")
@Tag("SRS-1")
@Tag("SRS-45")
@Tag("SRS-46")
@Tag("SRS-47")
@Tag("SRS-48")
@Tag("SRS-50")
@Tag("SRS-51")
@Tag("V4")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Application flow")
class ApplicationFlowTest {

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

    private void press(FxRobot robot, String id) {
        Keys.tabTo(robot, stage, id);
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
    }

    private static String text(FxRobot robot, String id) {
        return robot.lookup(id).queryAs(Label.class).getText();
    }

    private static boolean disabled(FxRobot robot, String id) {
        return robot.lookup(id).queryButton().isDisabled();
    }

    private static DocumentVersion version(Job job, DocumentBody body) {
        return new DocumentVersion(DocumentVersionId.random(), job.id(), 1, body, Instant.EPOCH);
    }

    @Test
    @DisplayName("prepare, approve, edit (approval voided), approve again, apply on the page, then a warning the second time")
    void demo(FxRobot robot) throws IOException {
        Path data = root.resolve("data");
        EvidenceItem api = anEvidence().project("REST API").build();
        Job job = aJob().title("Backend Developer").company("Example Co").url("https://jobs.example.com/apply/1")
                .build();
        DocumentVersion resume = version(job, aResume().claim(Section.PROJECTS, "Built a REST API", api).build());
        DocumentVersion letter = version(job, aLetter().claim(Section.LETTER, "I built a REST API.", api).build());
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                session.evidence().save(api);
                session.profile().saveContact(new ContactDetails("Juan Dela Cruz", "juan@example.com", "", ""));
                session.jobs().save(job);
                session.documentVersions().add(resume);
                session.documentVersions().add(letter);
            });
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        FakeDesktop desktop = new FakeDesktop();
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready()).withDesktop(desktop.adapters())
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
        robot.type(KeyCode.RIGHT, 2);
        waitForFxEvents();
        assertThat(text(robot, "#applicationJob")).isEqualTo("Backend Developer at Example Co");

        press(robot, "#prepareApplication");
        assertThat(text(robot, "#applicationDocuments")).isEqualTo("Resume, version 1; Cover letter, version 1");
        assertThat(disabled(robot, "#markApplied")).isTrue();
        assertThat(disabled(robot, "#openApplicationPage")).isTrue();

        press(robot, "#approveApplication");
        assertThat(text(robot, "#applicationStatus")).startsWith("Ready: approved on ");

        Keys.tabTo(robot, stage, "#fieldName");
        robot.write("Expected salary").type(KeyCode.TAB).write("40000");
        press(robot, "#setField");
        assertThat(text(robot, "#applicationStatus")).isEqualTo("Preparing: not approved as it is now");
        assertThat(disabled(robot, "#markApplied")).isTrue();
        assertThat(disabled(robot, "#openApplicationPage")).isTrue();

        press(robot, "#approveApplication");
        press(robot, "#saveResume");
        try (var document = new XWPFDocument(Files.newInputStream(
                root.resolve("Resume - Backend Developer at Example Co.docx")))) {
            assertThat(document.getParagraphs().stream().map(XWPFParagraph::getText)).contains("Built a REST API");
        }
        press(robot, "#openApplicationPage");
        assertThat(desktop.pages).containsExactly(URI.create("https://jobs.example.com/apply/1"));
        press(robot, "#markApplied");
        assertThat(text(robot, "#applicationStatus")).startsWith("Applied on ");

        press(robot, "#prepareApplication");
        press(robot, "#approveApplication");
        assertThat(text(robot, "#appliedBefore")).startsWith("You already applied for this position: Backend Developer"
                + " at Example Co on ");
        assertThat(robot.lookup("#approveAnyway").queryButton().getParent().getParent().isVisible()).isTrue();
        assertThat(stage.getScene().getFocusOwner().getId()).as("pressing twice approves nothing")
                .isEqualTo("cancelApproval");
        press(robot, "#cancelApproval");
        assertThat(text(robot, "#applicationStatus")).isEqualTo("Preparing: not approved as it is now");

        robot.interact(stage::close);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            Application applied = session.transactions().inTransaction(() -> session.applications().findAll())
                    .getLast();
            assertThat(applied.appliedAt()).isPresent();
            assertThat(applied.content().fields()).containsEntry("Expected salary", "40000");
            assertThat(applied.content().documents()).extracting(document -> document.version())
                    .containsExactly(resume.id(), letter.id());
            assertThat(session.submissionLog().of(applied.id())).extracting(SubmissionAttempt::state)
                    .containsExactly(State.SENT);
        }
    }
}
