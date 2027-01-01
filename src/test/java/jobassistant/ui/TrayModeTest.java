package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javafx.scene.control.Labeled;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import jobassistant.app.port.VaultInUseException;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;
import jobassistant.domain.source.SourceKind;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.Workflow;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.FileSkipNotices;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.FakeDesktop;
import jobassistant.testfixtures.MutableClock;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.wiring.DiscoveryAdapters;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** BDD.md section 11, the tray scenarios, with a fake tray and a clock the test moves. */
@Tag("ui")
@Tag("SRS-61")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Tray mode")
class TrayModeTest {

    private static final String FEED = "https://feeds.example.com/jobs.rss";

    @TempDir
    Path root;

    private final FakeDesktop desktop = new FakeDesktop();
    private final MutableClock clock = new MutableClock(Instant.parse("2027-01-05T06:00:00Z"), ZoneOffset.UTC);
    private final RecordingHttpGateway http = new RecordingHttpGateway();
    private final AtomicReference<Runnable> tick = new AtomicReference<>();
    private Path data;
    private Stage stage;

    @Start
    void start(Stage stage) {
        this.stage = stage;
    }

    @BeforeEach
    void vaultWithSchedule() {
        data = root.resolve("data");
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                session.sources().save(new JobSourceEntry(SourceId.random(), "Example RSS", SourceKind.RSS,
                        URI.create(FEED), true, Duration.ofSeconds(1)));
                session.settings().saveSchedule(Workflow.DISCOVERY, new Schedule(true, Duration.ofMinutes(5)));
            });
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        http.page(FEED, "application/rss+xml", "<rss version=\"2.0\"><channel><title>t</title></channel></rss>");
    }

    @AfterEach
    void end(FxRobot robot) {
        robot.interact(() -> {
            if (desktop.quit != null) {
                desktop.quit.run();
            }
            stage.close();
        });
    }

    private void unlock(FxRobot robot) {
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready()).withClock(clock)
                .withDiscovery(DiscoveryAdapters.standard(http, duration -> { }))
                .withDesktop(desktop.adapters())
                .withAutomation(new AutomationAdapters((period, task) -> {
                    tick.set(task);
                    return () -> tick.set(null);
                }, Runnable::run, new FileSkipNotices()));
        robot.interact(() -> new JobAssistantApp().start(stage, wiring));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();
    }

    /** As the window's own close button does. */
    private void closeWindow(FxRobot robot) {
        robot.interact(() -> {
            stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            stage.hide();
        });
        waitForFxEvents();
    }

    private VaultSession open() {
        return new H2Vaults(VaultFixture.settings()).open(data, VaultFixture.PASSPHRASE.toCharArray());
    }

    @Test
    @Tag("SRS-6")
    @Tag("SRS-64")
    @Tag("SRS-72")
    @DisplayName("Scenario: closing the window keeps the scheduler running, and a run that fails is reported in the tray")
    void closingWindowKeepsSchedulerRunning(FxRobot robot) {
        unlock(robot);
        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT, 5);
        Keys.tabTo(robot, stage, "#trayMode");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
        assertThat(desktop.iconShown()).isTrue();

        closeWindow(robot);
        assertThat(stage.isShowing()).isFalse();
        assertThat(desktop.exits).isZero();
        assertThat(desktop.notifications).singleElement().asString().startsWith("Still running");
        assertThatThrownBy(this::open).isInstanceOf(VaultInUseException.class);
        http.status(FEED, 500, Map.of(), "");
        for (int run = 0; run < 2; run++) {
            clock.advance(Duration.ofMinutes(5));
            robot.interact(tick.get());
        }

        assertThat(http.requestedUris()).as("one before closing, two after").hasSize(3);
        assertThat(desktop.notifications).as("a source that stays broken is reported once").hasSize(2).last().asString()
                .isEqualTo("Job discovery failed: The run of 2027-01-05 06:05 failed. The Automation tab of the"
                        + " application says why.");
        assertThat(desktop.mails).as("email is off").isEmpty();

        robot.interact(desktop.open);
        assertThat(stage.isShowing()).isTrue();
        assertThat(robot.lookup("#runNotice").queryAs(Labeled.class).getText()).contains("Job discovery failed");
        closeWindow(robot);
        assertThat(desktop.notifications).as("said once").hasSize(2);

        robot.interact(desktop.quit);
        assertThat(desktop.exits).isEqualTo(1);
        assertThat(desktop.iconShown()).isFalse();
        assertThat(tick.get()).isNull();
        open().close();
    }

    @Test
    @Tag("SRS-58")
    @DisplayName("without tray mode, closing the window locks the vault and ends the application")
    void ends(FxRobot robot) {
        unlock(robot);

        closeWindow(robot);

        assertThat(desktop.exits).isEqualTo(1);
        assertThat(desktop.iconShown()).isFalse();
        assertThat(tick.get()).isNull();
        open().close();
    }
}
