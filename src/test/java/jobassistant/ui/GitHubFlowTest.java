package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.GitHubFixtures;
import jobassistant.testfixtures.RecordingHttpGateway;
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

/** Wiring: save a token in Settings, then import two of three repositories, by keyboard (SRS-5, SRS-85). */
@Tag("ui")
@Tag("SRS-5")
@Tag("SRS-85")
@Tag("SRS-72")
@ExtendWith(ApplicationExtension.class)
@DisplayName("GitHub import by keyboard")
class GitHubFlowTest {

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
    @DisplayName("select alpha and gamma, import, and find no request for beta and no token outside the vault")
    void selectAndImport(FxRobot robot) throws Exception {
        Path data = root.resolve("data");
        new H2Vaults(VaultFixture.settings()).create(data, VaultFixture.PASSPHRASE.toCharArray()).close();
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        RecordingHttpGateway gateway = GitHubFixtures.account();
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready())
                .withGitHub(new GitHubApiClient(gateway, Clock.systemUTC()));
        robot.interact(() -> new JobAssistantApp().start(stage, wiring));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();

        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT, 3);
        Keys.tabTo(robot, stage, "#githubUser");
        robot.write(GitHubFixtures.USER);
        Keys.tabTo(robot, stage, "#githubToken");
        robot.write(GitHubFixtures.TOKEN);
        Keys.tabTo(robot, stage, "#saveGitHub");
        robot.type(KeyCode.SPACE);

        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.LEFT, 3);
        Keys.tabTo(robot, stage, "#githubImport");
        robot.type(KeyCode.SPACE);
        Keys.tabTo(robot, stage, "#loadRepositories");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#repo-0");
        robot.type(KeyCode.SPACE);
        Keys.tabTo(robot, stage, "#repo-2");
        robot.type(KeyCode.SPACE);
        Keys.tabTo(robot, stage, "#importRepositories");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();

        @SuppressWarnings("unchecked")
        List<EvidenceRow> rows = List.copyOf(robot.lookup("#evidenceTable").queryAs(TableView.class).getItems());
        assertThat(rows).extracting(EvidenceRow::source).containsOnly(
                "GitHub repository jreyes-dev/alpha", "GitHub repository jreyes-dev/gamma");
        assertThat(rows).extracting(EvidenceRow::status).containsOnly("Inferred");
        assertThat(gateway.requestedUris()).noneMatch(uri -> uri.contains("/beta"));
        assertThat(gateway.calls()).allSatisfy(call -> assertThat(call.headers())
                .containsEntry("Authorization", "Bearer " + GitHubFixtures.TOKEN));

        robot.interact(stage::close);
        assertThat(Files.readString(root.resolve("config").resolve(PropertiesAppConfigStore.FILE)))
                .doesNotContain(GitHubFixtures.TOKEN);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                assertThat(session.credentials().get("github.token")).hasValue(GitHubFixtures.TOKEN);
                assertThat(session.evidence().findAll()).extracting(EvidenceItem::text).contains("Java", "Kotlin");
            });
        }
    }
}
