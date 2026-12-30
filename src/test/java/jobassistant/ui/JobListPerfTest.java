package jobassistant.ui;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.infra.index.BgeEmbeddingModel;
import jobassistant.infra.vault.FileSkipNotices;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.FakeDesktop;
import jobassistant.testfixtures.NoDraftWriter;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.StubDocumentReader;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.ui.jobs.JobsView;
import jobassistant.ui.main.MainViewModel;
import jobassistant.wiring.AnalysisAdapters;
import jobassistant.wiring.DiscoveryAdapters;
import jobassistant.wiring.MatchingAdapters;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** SRS-75 with a real vault and embedding model: 1,000 analyzed jobs of 8 requirements, 200 evidence items. */
@Tag("slow")
@Tag("SRS-75")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Job list performance")
class JobListPerfTest {

    private static final int JOBS = 1_000;

    @TempDir
    Path root;

    private Stage stage;

    @Start
    void start(Stage stage) {
        this.stage = stage;
    }

    @Test
    @DisplayName("1,000 jobs are listed within 2 s, while scoring runs in the background")
    void listed(FxRobot robot) throws Exception {
        ExecutorService scoring = Executors.newSingleThreadExecutor();
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(root.resolve("data"),
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> fill(session));
            MainViewModel model = new MainViewModel(session, new CheckOllama(StubOllamaHealth.ready()),
                    StubDocumentReader.withText(""),
                    new GitHubApiClient(new RecordingHttpGateway(), Clock.systemUTC()), Clock.systemDefaultZone(),
                    DiscoveryAdapters.standard(new RecordingHttpGateway(), duration -> { }),
                    new AnalysisAdapters((endpoint, description, attempt) -> {
                        throw new AssertionError("Listing must not call the model");
                    }, new NoDraftWriter(), Set.of(), Runnable::run),
                    new MatchingAdapters(new BgeEmbeddingModel(), scoring),
                    new AutomationAdapters((period, task) -> () -> { }, Runnable::run, new FileSkipNotices()), new FakeDesktop().adapters(), Runnable::run, Platform::runLater);
            robot.interact(() -> {
                stage.setScene(new Scene(new JobsView(model.jobs(), model.sources()).root(), 1200, 800));
                stage.show();
            });

            long started = System.nanoTime();
            robot.interact(() -> {
                model.jobs().load();
                stage.getScene().getRoot().applyCss();
                stage.getScene().getRoot().layout();
            });
            Duration listed = Duration.ofNanos(System.nanoTime() - started);

            TableView<?> table = robot.lookup("#jobTable").queryTableView();
            assertThat(table.getItems()).hasSize(JOBS);
            Duration scored = awaitScores(model, started);
            started = System.nanoTime();
            robot.interact(model.jobs()::rescore);
            Duration again = awaitScores(model, started);
            System.out.printf("SRS-75: listed %d ms, first scores after %d ms, rescored in %d ms%n",
                    listed.toMillis(), scored.toMillis(), again.toMillis());
            assertThat(listed).isLessThan(Duration.ofSeconds(2));
        } finally {
            scoring.shutdownNow();
            scoring.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private static Duration awaitScores(MainViewModel model, long started) throws Exception {
        while (onFx(() -> model.jobs().scoring().get())) {
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofMinutes(3));
            Thread.sleep(20);
        }
        assertThat(onFx(() -> model.jobs().scoringFailed().get())).isFalse();
        return Duration.ofNanos(System.nanoTime() - started);
    }

    private static boolean onFx(java.util.function.BooleanSupplier question) throws Exception {
        var answer = new java.util.concurrent.CompletableFuture<Boolean>();
        Platform.runLater(() -> answer.complete(question.getAsBoolean()));
        return answer.get(60, TimeUnit.SECONDS);
    }

    private static void fill(VaultSession session) {
        for (int i = 0; i < 200; i++) {
            session.evidence().save(i % 4 == 0 ? anEvidence().project("Built synthetic system number " + i).build()
                    : anEvidence().skill("Synthetic skill " + i).build());
        }
        for (int i = 0; i < JOBS; i++) {
            int job = i;
            List<JobRequirement> requirements = IntStream.range(0, 8).mapToObj(part -> JobRequirement.required(
                    part < 4 ? RequirementCategory.SKILL : RequirementCategory.TECHNOLOGY,
                    "Requirement " + (job * 3 + part) % 1500)).toList();
            session.jobs().save(aJob().title("Role " + i).company("Company " + i).location("Place " + i % 40)
                    .url("https://jobs.example.com/" + i).build()
                    .withRequirements(requirements, AnalysisState.ANALYZED));
        }
    }
}
