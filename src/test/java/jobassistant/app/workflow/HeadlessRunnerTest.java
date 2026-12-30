package jobassistant.app.workflow;

import static jobassistant.app.workflow.WorkflowsFixture.FEED;
import static jobassistant.app.workflow.WorkflowsFixture.FOLDER;
import static jobassistant.app.workflow.WorkflowsFixture.PASSPHRASE;
import static jobassistant.app.workflow.WorkflowsFixture.rows;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.port.SkipNotices;
import jobassistant.app.workflow.HeadlessRunner.Outcome;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;
import jobassistant.testfixtures.InMemoryAppConfigStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 11, the headless scenarios; test list 6.9. */
@Tag("SRS-62")
@DisplayName("Headless run")
class HeadlessRunnerTest {

    private final WorkflowsFixture app = new WorkflowsFixture();
    private final InMemoryAppConfigStore config = new InMemoryAppConfigStore();
    private final List<SkipNotice> left = new ArrayList<>();
    private int opened;
    private final HeadlessRunner runner = new HeadlessRunner(app.vaults, config, new SkipNotices() {
        @Override
        public void leave(Path dataFolder, SkipNotice notice) {
            assertThat(dataFolder).isEqualTo(FOLDER);
            left.add(notice);
        }

        @Override
        public List<SkipNotice> take(Path dataFolder) {
            throw new AssertionError("Only the interface reads the notices");
        }
    }, session -> {
        opened++;
        return app.scheduler.runDue();
    }, app.clock);

    @BeforeEach
    void vault() {
        config.saveDataFolder(FOLDER);
    }

    private Outcome run(String passphrase) {
        return runner.run(passphrase.toCharArray());
    }

    private void discoveryIsDue() {
        app.source();
        app.http.page(FEED, "application/rss+xml", rows(1, 2));
        app.scheduler.save(Map.of(Workflow.DISCOVERY, new Schedule(true, Duration.ofHours(6))));
    }

    @Test
    @DisplayName("Scenario: a headless run executes the due tasks, and once done has nothing left to do")
    void runsDueTasks() {
        discoveryIsDue();

        Outcome.Ran ran = (Outcome.Ran) run(PASSPHRASE);

        assertThat(ran.runs()).extracting(WorkflowRun::workflow).containsExactly(Workflow.DISCOVERY);
        assertThat(app.vault.jobs().findAll()).hasSize(2);
        assertThat(run(PASSPHRASE)).isEqualTo(new Outcome.Ran(List.of()));
        assertThat(left).isEmpty();
    }

    @Test
    @Tag("SRS-63")
    @Tag("SRS-65")
    @Tag("V12")
    @DisplayName("Scenario: started while the interface is open, it writes nothing and leaves a notice")
    void skipsAndLeavesNoticeWhenLocked() {
        discoveryIsDue();
        app.vaults.openElsewhere(FOLDER);

        assertThat(run(PASSPHRASE)).isEqualTo(new Outcome.Skipped(SkipNotice.Reason.ALREADY_OPEN));

        assertThat(left).containsExactly(new SkipNotice(app.clock.instant(), SkipNotice.Reason.ALREADY_OPEN));
        assertThat(opened).isZero();
        assertThat(app.vault.workflowRuns().latest(10)).isEmpty();
        assertThat(app.http.requestedUris()).isEmpty();
    }

    @Test
    @Tag("SRS-58")
    @DisplayName("without the right passphrase nothing runs, and the interface can say why")
    void wrongPassphrase() {
        discoveryIsDue();

        assertThat(run("")).isEqualTo(new Outcome.Skipped(SkipNotice.Reason.NOT_UNLOCKED));
        assertThat(run("wrong horse")).isEqualTo(new Outcome.Skipped(SkipNotice.Reason.NOT_UNLOCKED));

        assertThat(left).hasSize(2);
        assertThat(opened).isZero();
    }

    @Test
    @DisplayName("without a vault, or when its upgrade fails, it says so and leaves no notice")
    void noVault() {
        app.vaults.failUpgrade(Path.of("backup"));
        assertThat(run(PASSPHRASE)).isEqualTo(new Outcome.UpgradeFailed(Path.of("backup")));
        config.saveDataFolder(Path.of("elsewhere"));
        assertThat(run(PASSPHRASE)).isEqualTo(new Outcome.NoVault());
        assertThat(left).isEmpty();
    }
}
