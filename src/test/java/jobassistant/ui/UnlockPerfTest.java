package jobassistant.ui;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.infra.vault.VaultSettings;
import jobassistant.testfixtures.FakeDesktop;
import jobassistant.testfixtures.NoDraftWriter;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.wiring.AnalysisAdapters;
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

/** SRS-77 with production key stretching, threads and embedding model: 1,000 analyzed jobs and 500 items. */
@Tag("slow")
@Tag("SRS-77")
@Tag("V10")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Unlock performance")
class UnlockPerfTest {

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
    @DisplayName("the window can be used within 10 s of the passphrase")
    void usable(FxRobot robot) throws Exception {
        Path data = root.resolve("data");
        try (VaultSession session = new H2Vaults(VaultSettings.defaults()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> fill(session));
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        Wiring production = Wiring.production();
        Wiring test = TestWiring.in(root, StubOllamaHealth.ready());
        Wiring wiring = new Wiring(test.config(), production.vaults(), test.health(), production.background(),
                production.fx(), test.suggestedDataFolder(), test.documentReader(), test.importPicker(),
                test.savePicker(), test.github(), test.clock(),
                DiscoveryAdapters.standard(new RecordingHttpGateway(), duration -> { }),
                new AnalysisAdapters(test.analysis().reader(), new NoDraftWriter(), java.util.Set.of(),
                        production.analysis().executor()), production.matching(), production.automation(),
                new FakeDesktop().adapters());
        robot.interact(() -> new JobAssistantApp().start(stage, wiring));

        long started = System.nanoTime();
        Platform.runLater(() -> {
            ((PasswordField) find("#unlockPassphrase")).setText(VaultFixture.PASSPHRASE);
            ((Button) find("#unlock")).fire();
        });
        await(() -> find("#mainTabs") != null, started);
        // Usable: the interface thread answers, and the knowledge base and jobs are there.
        await(() -> find("#evidenceTable") instanceof TableView<?> table && table.getItems().size() == 500, started);
        Duration usable = Duration.ofNanos(System.nanoTime() - started);

        System.out.printf("SRS-77: usable %d ms after the passphrase%n", usable.toMillis());
        assertThat(usable).isLessThan(Duration.ofSeconds(10));
    }

    private Node find(String id) {
        return stage.getScene().lookup(id);
    }

    private static void await(BooleanSupplier condition, long started) throws Exception {
        while (true) {
            var answer = new CompletableFuture<Boolean>();
            Platform.runLater(() -> answer.complete(condition.getAsBoolean()));
            if (answer.get(60, TimeUnit.SECONDS)) {
                return;
            }
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofMinutes(1));
            Thread.sleep(20);
        }
    }

    private static void fill(VaultSession session) {
        for (int i = 0; i < 500; i++) {
            session.evidence().save(i % 4 == 0 ? anEvidence().project("Built synthetic system number " + i).build()
                    : anEvidence().skill("Synthetic skill " + i).build());
        }
        for (int i = 0; i < 1_000; i++) {
            int job = i;
            List<JobRequirement> requirements = IntStream.range(0, 8).mapToObj(part -> JobRequirement.required(
                    part < 4 ? RequirementCategory.SKILL : RequirementCategory.TECHNOLOGY,
                    "Requirement " + (job * 3 + part) % 1500)).toList();
            session.jobs().save(aJob().title("Role " + i).company("Company " + i)
                    .url("https://jobs.example.com/" + i).build()
                    .withRequirements(requirements, AnalysisState.ANALYZED));
        }
    }
}
