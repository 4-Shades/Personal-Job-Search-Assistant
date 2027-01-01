package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;
import jobassistant.domain.source.SourceKind;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.FileSkipNotices;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.ui.automation.RunRow;
import jobassistant.wiring.DiscoveryAdapters;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** Wiring: schedule discovery with a broken source, see the notice, repair it and retry, by keyboard. */
@Tag("ui")
@Tag("SRS-20")
@Tag("SRS-60")
@Tag("SRS-63")
@Tag("SRS-64")
@Tag("SRS-65")
@Tag("SRS-72")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Automation by keyboard")
class AutomationFlowTest {

    private static final String FEED = "https://feeds.example.com/jobs.rss";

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

    private static List<RunRow> runs(FxRobot robot) {
        @SuppressWarnings("unchecked")
        TableView<RunRow> table = robot.lookup("#runs").queryAs(TableView.class);
        return List.copyOf(table.getItems());
    }

    private void press(FxRobot robot, String id) {
        Keys.tabTo(robot, stage, id);
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
    }

    @Test
    @DisplayName("a scheduled run that fails is shown and logged, and its retry stores the jobs once")
    void failAndRetry(FxRobot robot) throws Exception {
        Path data = root.resolve("data");
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> session.sources().save(new JobSourceEntry(SourceId.random(), "Example RSS",
                    SourceKind.RSS, URI.create(FEED), true, Duration.ofSeconds(1))));
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        RecordingHttpGateway http = new RecordingHttpGateway().status(FEED, 500, Map.of(), "");
        AtomicReference<Runnable> tick = new AtomicReference<>();
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready())
                .withDiscovery(DiscoveryAdapters.standard(http, duration -> { }))
                .withAutomation(new AutomationAdapters((period, task) -> {
                    tick.set(task);
                    return () -> tick.set(null);
                }, Runnable::run, new FileSkipNotices()));
        new FileSkipNotices().leave(data, new SkipNotice(Instant.parse("2027-01-05T06:00:00Z"),
                SkipNotice.Reason.ALREADY_OPEN));
        robot.interact(() -> new JobAssistantApp().start(stage, wiring));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT, 6);
        waitForFxEvents();

        assertThat(robot.lookup("#runNotice").queryAs(Labeled.class).getText())
                .contains("was skipped", "the application was already open");
        press(robot, "#dismissNotice");
        assertThat(robot.lookup("#skippedRuns").queryAs(Labeled.class).getText()).contains("was skipped");
        press(robot, "#scheduleDiscovery");
        press(robot, "#saveSchedules");

        assertThat(robot.lookup("#runNotice").queryAs(Labeled.class).getText()).contains("Job discovery failed");
        assertThat(runs(robot)).singleElement().satisfies(row -> {
            assertThat(row.state()).isEqualTo("Failed");
            assertThat(row.startedBy()).isEqualTo("Schedule");
        });
        press(robot, "#dismissNotice");
        assertThat(robot.lookup("#runNotice").query().getParent().isVisible()).isFalse();
        robot.interact(tick.get());
        assertThat(runs(robot)).as("not due again yet").hasSize(1);

        http.page(FEED, "application/rss+xml", new String(
                getClass().getResourceAsStream("/feeds/example-rss.xml").readAllBytes(),
                StandardCharsets.UTF_8));
        Keys.tabTo(robot, stage, "#runs");
        robot.type(KeyCode.HOME);
        waitForFxEvents();
        press(robot, "#retryRun");

        assertThat(runs(robot)).extracting(RunRow::state).containsExactly("Succeeded", "Failed");
        assertThat(runs(robot).getFirst().message()).startsWith("2 new jobs");
        assertThat(robot.lookup("#runs").queryAs(TableView.class).getSelectionModel().getSelectedIndex())
                .as("the failed run is still selected").isEqualTo(1);
        robot.interact(stage::close);
        assertThat(tick.get()).as("the ticker stops with the window").isNull();
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            assertThat(session.transactions().inTransaction(session.jobs()::findAll)).hasSize(2);
        }
    }
}
