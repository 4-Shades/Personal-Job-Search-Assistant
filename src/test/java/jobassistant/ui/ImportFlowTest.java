package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.profile.Employment;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.ImportFixtures;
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

/** Wiring (TDD.md section 9): import a resume, see Inferred items, accept a suggestion, by keyboard. */
@Tag("ui")
@Tag("SRS-7")
@Tag("SRS-72")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Import by keyboard")
class ImportFlowTest {

    @TempDir
    Path root;

    @TempDir
    Path downloads;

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
    @DisplayName("import a resume, confirm nothing yet, and accept the suggested employment")
    void importAndAccept(FxRobot robot) {
        Path data = root.resolve("data");
        new H2Vaults(VaultFixture.settings()).create(data, VaultFixture.PASSPHRASE.toCharArray()).close();
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        Path resume = ImportFixtures.resumePdf(downloads);
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready()).withImportPicker(owner -> Optional.of(resume));
        robot.interact(() -> new JobAssistantApp().start(stage, wiring));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();

        Keys.tabTo(robot, stage, "#importFile");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();

        assertThat(robot.lookup("#importMessage").queryAs(Label.class).getText())
                .startsWith("Imported resume.pdf: 10 items added as Inferred.");
        @SuppressWarnings("unchecked")
        List<EvidenceRow> rows = List.copyOf(robot.lookup("#evidenceTable").queryAs(TableView.class).getItems());
        assertThat(rows).hasSize(10).allSatisfy(row -> {
            assertThat(row.status()).isEqualTo("Inferred");
            assertThat(row.source()).isEqualTo("resume.pdf");
        });

        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT);
        Keys.tabTo(robot, stage, "#profileSuggestions");
        robot.type(KeyCode.HOME);
        assertThat(robot.lookup("#profileSuggestions").queryAs(ListView.class).getItems()).hasSize(3);
        Keys.tabTo(robot, stage, "#acceptSuggestion");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();

        robot.interact(stage::close);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                assertThat(session.evidence().findAll()).hasSize(10)
                        .extracting(EvidenceItem::status).containsOnly(EvidenceStatus.INFERRED);
                assertThat(session.profile().load().fields()).containsExactly(Employment.between(
                        "Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3)));
                assertThat(session.documents().fileNames()).containsExactly("resume.pdf");
            });
        }
    }
}
