package jobassistant.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.ui.jobs.JobRow;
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

/** Wiring: add a permitted feed and an unpermitted board, run discovery, by keyboard (SRS-14, SRS-15, V6). */
@Tag("ui")
@Tag("SRS-14")
@Tag("SRS-15")
@Tag("V6")
@Tag("SRS-72")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Job discovery by keyboard")
class DiscoveryFlowTest {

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

    private static String feed() throws IOException {
        try (InputStream in = DiscoveryFlowTest.class.getResourceAsStream("/feeds/example-rss.xml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void addSource(FxRobot robot, String name, String url, boolean permitted) {
        Keys.tabTo(robot, stage, "#sourceName");
        robot.write(name);
        Keys.tabTo(robot, stage, "#sourceUrl");
        robot.write(url);
        if (permitted) {
            Keys.tabTo(robot, stage, "#sourcePermitted");
            robot.type(KeyCode.SPACE);
        }
        Keys.tabTo(robot, stage, "#addSource");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
    }

    @Test
    @DisplayName("the permitted feed's jobs are saved once each, and the unpermitted board gets no request")
    void runDiscovery(FxRobot robot) throws IOException {
        Path data = root.resolve("data");
        new H2Vaults(VaultFixture.settings()).create(data, VaultFixture.PASSPHRASE.toCharArray()).close();
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        RecordingHttpGateway http = new RecordingHttpGateway().page(FEED, "application/rss+xml", feed());
        Wiring wiring = TestWiring.in(root, StubOllamaHealth.ready())
                .withDiscovery(DiscoveryAdapters.standard(http, duration -> { }));
        robot.interact(() -> new JobAssistantApp().start(stage, wiring));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#mainTabs");
        robot.type(KeyCode.RIGHT, 2);

        Keys.tabTo(robot, stage, "#manageSources");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();
        addSource(robot, "Example RSS", FEED, true);
        addSource(robot, "Unlisted Board", "https://unlisted.example.net/jobs", false);
        Keys.tabTo(robot, stage, "#runDiscovery");
        robot.type(KeyCode.SPACE);
        waitForFxEvents();

        @SuppressWarnings("unchecked")
        List<String> log = List.copyOf(robot.lookup("#discoveryLog").queryAs(ListView.class).getItems());
        assertThat(log).contains("Example RSS: 2 new jobs, 1 already saved",
                "Unlisted Board: Skipped: not marked as permitted");
        @SuppressWarnings("unchecked")
        List<JobRow> rows = List.copyOf(robot.lookup("#jobTable").queryAs(TableView.class).getItems());
        assertThat(rows).extracting(JobRow::source).containsOnly("Example RSS");
        assertThat(rows).extracting(JobRow::title).containsExactlyInAnyOrder("Java Developer", "QA Engineer");
        assertThat(http.requestedUris()).containsExactly(FEED);

        robot.interact(stage::close);
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).open(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            assertThat(session.transactions().inTransaction(session.sources()::findAll)).hasSize(2);
        }
    }
}
