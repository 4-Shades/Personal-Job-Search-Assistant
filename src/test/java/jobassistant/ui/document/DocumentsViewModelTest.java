package jobassistant.ui.document;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import javafx.beans.property.SimpleObjectProperty;
import jobassistant.app.document.ExportDocument;
import jobassistant.app.document.GenerateDocuments;
import jobassistant.app.document.ManageDocuments;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.app.port.DraftWriter;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.infra.index.InMemoryEvidenceIndex;
import jobassistant.infra.llm.OllamaDraftWriter;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.NoDraftWriter;
import jobassistant.testfixtures.ScriptedChatModel;
import jobassistant.ui.jobs.JobRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SRS-34")
@Tag("SRS-35")
@DisplayName("Documents tab")
class DocumentsViewModelTest {

    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    private static final String BULLET = "{\"sentences\":[{\"facts\":[1],\"text\":\"Built a REST API\"}]}";
    private static final String LETTER = "{\"sentences\":[{\"facts\":[1],\"text\":\"I built a REST API.\"},"
            + "{\"facts\":[1],\"text\":\"I led 12 engineers.\"}]}";

    private final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final SimpleObjectProperty<JobRow> selectedJob = new SimpleObjectProperty<>();
    private final Deque<Runnable> waiting = new ArrayDeque<>();
    private final EvidenceItem api = anEvidence().project("REST API").build();
    private final Job job = aJob().title("Backend Developer").company("Acme Corp").build().withRequirements(
            List.of(JobRequirement.required(RequirementCategory.TECHNOLOGY, "REST")), AnalysisState.ANALYZED);

    @BeforeEach
    void store() {
        vault.evidence().save(api);
        vault.jobs().save(job);
    }

    private DocumentsViewModel model(DraftWriter writer, Executor background) {
        Clock clock = Clock.fixed(Instant.parse("2026-12-29T23:30:00Z"), MANILA);
        var manage = new ManageDocuments(vault.transactions(), vault.documentVersions(), vault.jobs(), vault.evidence(),
                vault.profile(), Set.of(), clock);
        return new DocumentsViewModel(new GenerateDocuments(vault.transactions(), vault.jobs(), vault.settings(),
                new MatchEvidence(vault.transactions(), vault.evidence(),
                        new InMemoryEvidenceIndex(new HashEmbeddingModel())), manage, writer)::generate,
                manage, new ExportDocument(manage, lines -> new byte[0]), selectedJob, background, Runnable::run,
                Runnable::run, MANILA);
    }

    private static DraftWriter scripted(String... replies) {
        ScriptedChatModel chat = ScriptedChatModel.replying(replies);
        return new OllamaDraftWriter(settings -> chat);
    }

    private static JobRow row(Job job) {
        return new JobRow(job, List.of(), MANILA, Optional.empty());
    }

    @Test
    @Tag("SRS-70")
    @Tag("SRS-71")
    @DisplayName("generating runs in the background and then shows the new resume")
    void generate() {
        DocumentsViewModel model = model(scripted(BULLET, LETTER), waiting::add);
        assertThat(model.canGenerate().get()).isFalse();
        assertThat(model.jobText().get()).isEqualTo("Select a job in the Jobs tab first.");
        selectedJob.set(row(job));
        assertThat(model.jobText().get()).isEqualTo("Backend Developer at Acme Corp");

        model.generate();
        model.generate();
        assertThat(model.generating().get()).isTrue();
        assertThat(waiting).hasSize(1);
        waiting.remove().run();

        assertThat(model.generating().get()).isFalse();
        assertThat(model.message().get()).isEqualTo("Saved a resume and a cover letter. 1 sentence from the model said"
                + " more than your evidence and was not used.");
        assertThat(model.versions()).extracting(VersionRow::label).containsExactlyInAnyOrder(
                "Cover letter, version 1, 2026-12-30 07:30", "Resume, version 1, 2026-12-30 07:30");
        assertThat(model.review().lines()).extracting(ReviewLine::text).containsExactly("Projects", "Built a REST API");
        assertThat(model.review().checkText().get()).startsWith("Every claim is supported by Verified evidence.");
    }

    @Test
    @Tag("SRS-39")
    @DisplayName("a claim whose evidence was deleted is marked with the reason")
    void flagged() {
        DocumentsViewModel model = model(scripted(BULLET, LETTER), Runnable::run);
        selectedJob.set(row(job));
        model.generate();
        vault.evidence().delete(api.id());

        model.refresh();

        assertThat(model.review().lines()).extracting(ReviewLine::check).containsExactly("",
                "Not supported: Linked evidence was deleted");
        assertThat(model.review().checkText().get()).startsWith("Not supported: 1 of 1 claim.");
    }

    @Test
    @DisplayName("another job shows its own documents, and a new score of the same job changes nothing")
    void switchJobs() {
        DocumentsViewModel model = model(scripted(BULLET, LETTER), Runnable::run);
        selectedJob.set(row(job));
        model.generate();
        VersionRow letter = model.versions().stream().filter(row -> row.label().startsWith("Cover")).findFirst()
                .orElseThrow();
        model.selected().set(letter);

        selectedJob.set(row(job));
        assertThat(model.selected().get()).isSameAs(letter);

        selectedJob.set(row(aJob().title("Other").build()));
        assertThat(model.versions()).isEmpty();
        assertThat(model.review().lines()).isEmpty();
    }

    @Test
    @DisplayName("documents of a job that is no longer selected do not replace what is shown")
    void switchedMeanwhile() {
        DocumentsViewModel model = model(scripted(BULLET, LETTER), waiting::add);
        selectedJob.set(row(job));
        model.generate();
        selectedJob.set(null);

        waiting.remove().run();

        assertThat(model.versions()).isEmpty();
        selectedJob.set(row(job));
        assertThat(model.versions()).hasSize(2);
    }

    @Test
    @Tag("SRS-3")
    @DisplayName("why nothing was generated is explained")
    void failures() {
        DocumentsViewModel model = model(new NoDraftWriter(), Runnable::run);
        selectedJob.set(row(job));
        model.generate();
        assertThat(model.message().get()).isEqualTo("No model in this test");

        vault.evidence().delete(api.id());
        model.generate();
        assertThat(model.message().get()).startsWith("There is no Verified experience");
        assertThat(model.canGenerate().get()).isTrue();
    }
}
