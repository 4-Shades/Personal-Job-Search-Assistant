package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import java.util.List;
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

        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();

        // Confirm the imported skill.
        Keys.tabTo(robot, stage, "#evidenceTable");
        robot.type(KeyCode.HOME);
        assertThat(rows(robot)).extracting(EvidenceRow::status, EvidenceRow::source)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Inferred", "resume.pdf"));
        Keys.tabTo(robot, stage, "#confirmEvidence");
        robot.type(KeyCode.SPACE);
        assertThat(rows(robot)).extracting(EvidenceRow::status).containsExactly("Verified");

        // Add a project by hand.
        Keys.tabTo(robot, stage, "#newEvidence");
        robot.type(KeyCode.SPACE);
        Keys.tabTo(robot, stage, "#evidenceText");
        robot.write("Built a REST API for inventory tracking").type(KeyCode.ENTER);
        assertThat(rows(robot)).extracting(EvidenceRow::text)
                .containsExactly("Spring Boot", "Built a REST API for inventory tracking");

        // Delete it again: Delete asks, and the Delete button in the prompt confirms.
        Keys.tabTo(robot, stage, "#evidenceTable");
        robot.type(KeyCode.END).type(KeyCode.DELETE);
        Keys.tabTo(robot, stage, "#deleteYes");
        robot.type(KeyCode.SPACE);
        assertThat(rows(robot)).extracting(EvidenceRow::text).containsExactly("Spring Boot");

        // Profile tab: an employment and the job targets.
        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT);
        Keys.tabTo(robot, stage, "#profileFirst");
        robot.write("Acme Corp");
        Keys.tabTo(robot, stage, "#profileSecond");
        robot.write("Junior Developer");
        Keys.tabTo(robot, stage, "#profileStart");
        robot.write("2025-06");
        Keys.tabTo(robot, stage, "#profileEnd");
        robot.write("2026-03").type(KeyCode.ENTER);
        Keys.tabTo(robot, stage, "#targetRoles");
        robot.write("Java Developer");
        Keys.tabTo(robot, stage, "#targetRemote");
        robot.type(KeyCode.SPACE);
        Keys.tabTo(robot, stage, "#saveTargets");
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
