package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.JobTargets;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.ui.knowledge.EvidenceRow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/**
 * Wiring and keyboard reach (TDD.md section 9, start of SRS-72): every knowledge base and
 * profile action is done here with the keyboard alone, against a real vault.
 */
@Tag("ui")
@Tag("SRS-1")
@Tag("SRS-72")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Knowledge base and profile by keyboard")
class KnowledgeBaseFlowTest {

    private static final int MAX_TABS = 60;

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

    private Path data() {
        return root.resolve("data");
    }

    private H2Vaults vaults() {
        return new H2Vaults(VaultFixture.settings());
    }

    private void seedVaultWithInferredSkill() {
        try (VaultSession session = vaults().create(data(), VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> session.evidence().save(
                    EvidenceItem.derived(EvidenceType.SKILL, "Spring Boot", EvidenceSource.document("resume.pdf"))));
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data());
    }

    /** Presses Tab until the node with the id has focus: proves it can be reached by keyboard. */
    private static void tabTo(FxRobot robot, String id) {
        for (int i = 0; i < MAX_TABS; i++) {
            Node focused = robot.targetWindow().getScene().getFocusOwner();
            if (focused != null && id.equals("#" + focused.getId())) {
                return;
            }
            robot.type(KeyCode.TAB);
        }
        throw new AssertionError(id + " was not reached with " + MAX_TABS + " presses of Tab");
    }

    @SuppressWarnings("unchecked")
    private static List<EvidenceRow> rows(FxRobot robot) {
        return List.copyOf(robot.lookup("#evidenceTable").queryAs(TableView.class).getItems());
    }

    @Test
    @DisplayName("unlock, confirm, add and delete evidence, and fill in the profile and targets")
    void everythingByKeyboard(FxRobot robot) {
        seedVaultWithInferredSkill();
        robot.interact(() -> new JobAssistantApp().start(stage, TestWiring.in(root, StubOllamaHealth.ready())));
        waitForFxEvents();

        tabTo(robot, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();

        // Confirm the imported skill.
        tabTo(robot, "#evidenceTable");
        robot.type(KeyCode.HOME);
        assertThat(rows(robot)).extracting(EvidenceRow::status, EvidenceRow::source)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Inferred", "resume.pdf"));
        tabTo(robot, "#confirmEvidence");
        robot.type(KeyCode.SPACE);
        assertThat(rows(robot)).extracting(EvidenceRow::status).containsExactly("Verified");

        // Add a project by hand.
        tabTo(robot, "#newEvidence");
        robot.type(KeyCode.SPACE);
        tabTo(robot, "#evidenceText");
        robot.write("Built a REST API for inventory tracking").type(KeyCode.ENTER);
        assertThat(rows(robot)).extracting(EvidenceRow::text)
                .containsExactly("Spring Boot", "Built a REST API for inventory tracking");

        // Delete it again: Delete asks, and the Delete button in the prompt confirms.
        tabTo(robot, "#evidenceTable");
        robot.type(KeyCode.END).type(KeyCode.DELETE);
        tabTo(robot, "#deleteYes");
        robot.type(KeyCode.SPACE);
        assertThat(rows(robot)).extracting(EvidenceRow::text).containsExactly("Spring Boot");

        // Profile tab: an employment and the job targets.
        tabTo(robot, "#mainTabs");
        robot.type(KeyCode.RIGHT);
        tabTo(robot, "#profileFirst");
        robot.write("Acme Corp");
        tabTo(robot, "#profileSecond");
        robot.write("Junior Developer");
        tabTo(robot, "#profileStart");
        robot.write("2025-06");
        tabTo(robot, "#profileEnd");
        robot.write("2026-03").type(KeyCode.ENTER);
        tabTo(robot, "#targetRoles");
        robot.write("Java Developer");
        tabTo(robot, "#targetRemote");
        robot.type(KeyCode.SPACE);
        tabTo(robot, "#saveTargets");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();

        robot.interact(stage::close);
        try (VaultSession session = vaults().open(data(), VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                assertThat(session.evidence().findAll()).singleElement()
                        .extracting(EvidenceItem::text, EvidenceItem::status)
                        .containsExactly("Spring Boot", EvidenceStatus.VERIFIED);
                assertThat(session.profile().load().fields()).containsExactly(Employment.between("Acme Corp",
                        "Junior Developer", java.time.YearMonth.of(2025, 6), java.time.YearMonth.of(2026, 3)));
                assertThat(session.targets().load()).isEqualTo(new JobTargets(List.of("Java Developer"),
                        List.of(), java.util.Set.of(WorkArrangement.REMOTE)));
            });
        }
    }
}
