package jobassistant.ui.main;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.OllamaStatus;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.domain.job.JobAnalysis;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.match.Factor;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.infra.vault.FileSkipNotices;
import jobassistant.testfixtures.FakeDesktop;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.NoDraftWriter;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.StubDocumentReader;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.ui.AutomationAdapters;
import jobassistant.ui.jobs.DetailLine;
import jobassistant.wiring.AnalysisAdapters;
import jobassistant.wiring.DiscoveryAdapters;
import jobassistant.wiring.MatchingAdapters;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 3, after unlock: the Ollama banner and the Ollama settings (SRS-2, SRS-3). */
@Tag("unit")
@Tag("SRS-3")
@Tag("V14")
@DisplayName("Main view model")
class MainViewModelTest {

    private final VaultSession session = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final StubOllamaHealth health = StubOllamaHealth.modelMissing();

    private final HashEmbeddingModel embedding = new HashEmbeddingModel();

    private MainViewModel open() {
        MainViewModel model = new MainViewModel(session, new CheckOllama(health), StubDocumentReader.withText(""),
                new GitHubApiClient(new RecordingHttpGateway(), Clock.systemUTC()), Clock.systemDefaultZone(),
                DiscoveryAdapters.standard(new RecordingHttpGateway(), duration -> { }),
                new AnalysisAdapters((endpoint, description, attempt) -> {
                    throw new AssertionError("Opening the window must not call the model");
                }, new NoDraftWriter(), Set.of(), Runnable::run), new MatchingAdapters(embedding, Runnable::run),
                new AutomationAdapters((period, task) -> () -> { }, Runnable::run, new FileSkipNotices()), new FakeDesktop().adapters(),
                Runnable::run, Runnable::run);
        model.start();
        return model;
    }

    @Test
    @DisplayName("Scenario: the model has not been pulled: on opening, the banner says so with the pull command")
    void bannerShowsMissingModel() {
        MainViewModel model = open();

        assertThat(model.ollama().ready().get()).isFalse();
        assertThat(model.ollama().summary().get()).contains("llama3.2:3b is not installed");
        assertThat(model.ollama().steps()).contains("Run this command: ollama pull llama3.2:3b");
    }

    @Test
    @Tag("SRS-2")
    @DisplayName("Scenario: the Ollama address and model are configurable: saving stores them and checks there")
    void settingsAreSavedAndChecked() {
        MainViewModel model = open();
        health.answer(new OllamaStatus.Ready());

        model.ollama().address().set("http://127.0.0.1:11500");
        model.ollama().check();

        OllamaEndpoint expected = OllamaEndpoint.parse("http://127.0.0.1:11500", "llama3.2:3b");
        assertThat(session.transactions().inTransaction(session.settings()::ollamaEndpoint)).isEqualTo(expected);
        assertThat(health.checked()).last().isEqualTo(expected);
        assertThat(model.ollama().ready().get()).isTrue();
    }

    @Test
    @DisplayName("shows which data folder is open")
    void namesFolder() {
        assertThat(open().folderText()).isEqualTo("Vault: " + Path.of("data"));
    }

    @Test
    @Tag("SRS-78")
    @DisplayName("Scenario: the index is rebuilt at start")
    void rebuildsIndex() {
        session.transactions().run(() -> session.evidence().save(anEvidence().skill("Docker").build()));

        open();

        assertThat(embedding.embedded()).containsExactly("Docker");
    }

    @Test
    @Tag("SRS-11")
    @Tag("SRS-31")
    @DisplayName("deleting evidence in the knowledge base changes the open job's match at once")
    void evidenceChangeReachesJobs() {
        session.transactions().run(() -> {
            session.evidence().save(anEvidence().skill("COBOL").build());
            session.jobs().save(aJob().build().analyzed(new JobAnalysis(WorkArrangement.NOT_STATED,
                    OptionalInt.empty(), Optional.empty(),
                    List.of(JobRequirement.required(RequirementCategory.TECHNOLOGY, "COBOL")))));
        });
        MainViewModel model = open();
        model.jobs().selected().set(model.jobs().rows().getFirst());
        assertThat(model.jobs().details()).extracting(DetailLine::text)
                .contains("Required technology: COBOL - Strong");
        assertThat(model.jobs().rows().getFirst().missing()).isEmpty();

        model.evidence().selected().set(model.evidence().rows().getFirst());
        model.evidence().requestDelete();
        model.evidence().confirmDelete();

        assertThat(model.jobs().details()).extracting(DetailLine::text)
                .contains("Required technology: COBOL - Missing");
        assertThat(model.jobs().rows().getFirst().missing()).isEqualTo("Missing required: 1");
    }

    @Test
    @Tag("SRS-29")
    @Tag("SRS-30")
    @DisplayName("saving weights or targets rescores the jobs")
    void weightsAndTargetsReachJobs() {
        session.transactions().run(() -> {
            session.evidence().save(anEvidence().skill("COBOL").build());
            session.jobs().save(aJob().title("Clerk").build().analyzed(new JobAnalysis(WorkArrangement.NOT_STATED,
                    OptionalInt.empty(), Optional.empty(), List.of(
                            JobRequirement.required(RequirementCategory.TECHNOLOGY, "COBOL"),
                            JobRequirement.required(RequirementCategory.SKILL, "Mentoring")))));
        });
        MainViewModel model = open();
        String first = model.jobs().rows().getFirst().score();

        model.profile().roles().set("Clerk");
        model.profile().saveTargets();
        String withTargets = model.jobs().rows().getFirst().score();
        model.weights().weight(Factor.SKILLS).set("0");
        model.weights().weight(Factor.TECHNOLOGY).set("0.55");
        model.weights().save();

        assertThat(withTargets).isNotEqualTo(first);
        assertThat(model.jobs().rows().getFirst().score()).isNotEqualTo(withTargets);
    }
}
