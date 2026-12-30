package jobassistant.app.workflow;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jobassistant.app.analysis.AnalyzeJob;
import jobassistant.app.discovery.DiscoverJobs;
import jobassistant.app.document.GenerateDocuments;
import jobassistant.app.document.ManageDocuments;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.app.matching.ScoreJobs;
import jobassistant.app.port.DraftWriter;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.app.port.Notifier;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.RequirementReader;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobAnalysis;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;
import jobassistant.domain.source.SourceKind;
import jobassistant.domain.workflow.WorkflowRun;
import jobassistant.infra.index.InMemoryEvidenceIndex;
import jobassistant.testfixtures.FakeJobSource;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.MutableClock;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.RecordingSleeper;

/** The workflows over fakes: a feed, a model that can be switched off, and a clock the test moves. */
public final class WorkflowsFixture {

    public static final String FEED = "https://feeds.example.com/jobs";

    public final MutableClock clock = new MutableClock(Instant.parse("2027-01-05T06:00:00Z"), ZoneOffset.UTC);
    public static final Path FOLDER = Path.of("data");
    public static final String PASSPHRASE = "correct horse";

    public final FakeVaults vaults = new FakeVaults();
    public final VaultSession vault = vaults.create(FOLDER, PASSPHRASE.toCharArray());
    public final RecordingHttpGateway http = new RecordingHttpGateway();
    public final List<WorkflowRun> notified = new ArrayList<>();
    public final List<String> analyzed = new ArrayList<>();
    /** After how many more model calls the model stops answering. */
    public int modelCallsLeft = Integer.MAX_VALUE;
    /** Hears of the runs as well, if set. */
    public Notifier listener;
    public final RunRecorder recorder = new RunRecorder(vault.transactions(), vault.workflowRuns(), new Notifier() {
        @Override
        public void runFailed(WorkflowRun run) {
            notified.add(run);
            if (listener != null) {
                listener.runFailed(run);
            }
        }

        @Override
        public void runRecorded(WorkflowRun run) {
            if (listener != null) {
                listener.runRecorded(run);
            }
        }
    }, clock);
    public final Workflows workflows = workflows();
    public final Scheduler scheduler = new Scheduler(vault.transactions(), vault.settings(), vault.workflowRuns(), workflows,
            clock);

    private Workflows workflows() {
        MatchEvidence matching = new MatchEvidence(vault.transactions(), vault.evidence(),
                new InMemoryEvidenceIndex(new HashEmbeddingModel()));
        ManageDocuments documents = new ManageDocuments(vault.transactions(), vault.documentVersions(), vault.jobs(),
                vault.evidence(), vault.profile(), Set.of(), clock);
        return new Workflows(recorder,
                new DiscoverJobs(vault.transactions(), vault.sources(), List.of(new FakeJobSource(SourceKind.RSS)), http,
                        new JobIntake(vault.transactions(), vault.jobs(), vault.duplicates(), clock), clock,
                        new RecordingSleeper(clock)),
                new AnalyzeJob(vault.transactions(), vault.jobs(), vault.settings(), (endpoint, description, attempt) -> {
                    callModel();
                    analyzed.add(description);
                    return new RequirementReader.Reply.Valid(JobAnalysis.nothingStated(), true, false);
                }),
                new GenerateDocuments(vault.transactions(), vault.jobs(), vault.settings(), matching, documents,
                        new Writer()),
                new ScoreJobs(vault.transactions(), vault.jobs(), matching, vault.profile(), vault.targets(),
                        vault.settings(), clock),
                vault.transactions(), vault.jobs(), vault.documentVersions(), new ModelTurn(Runnable::run), clock);
    }

    private void callModel() {
        if (modelCallsLeft-- <= 0) {
            throw new LlmUnavailableException("Ollama cannot be reached.", null);
        }
    }

    private final class Writer implements DraftWriter {

        @Override
        public Reply bullets(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
            callModel();
            return written(items);
        }

        @Override
        public Reply letter(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
            return bullets(endpoint, items, attempt);
        }

        private static Reply written(List<EvidenceItem> items) {
            return new Reply.Written(items.stream().map(item -> new Sentence(item.text(), Set.of(item.id()))).toList());
        }
    }

    /** A permitted feed. */
    public void source() {
        vault.sources().save(new JobSourceEntry(SourceId.random(), "Example RSS", SourceKind.RSS, URI.create(FEED), true,
                Duration.ofSeconds(1)));
    }

    /** Feed rows with these numbers. */
    public static String rows(int from, int to) {
        StringBuilder rows = new StringBuilder();
        for (int i = from; i <= to; i++) {
            rows.append("id-%d|Role %d|Company %d|Manila|https://jobs.example.com/%d|Description %d\n"
                    .formatted(i, i, i, i, i));
        }
        return rows.toString();
    }

    public void serverError(String url) {
        http.status(url, 500, Map.of(), "");
    }

    public Job waitingJob(String title) {
        Job job = aJob().title(title).description("Description of " + title).build();
        vault.jobs().save(job);
        return job;
    }

    /** A job the evidence of {@link #evidence} covers fully, or not at all. */
    public Job analyzedJob(String title, boolean fits) {
        Job job = aJob().title(title).company("Example Co").build().withRequirements(List.of(
                JobRequirement.required(RequirementCategory.TECHNOLOGY, fits ? "Java" : "COBOL")), AnalysisState.ANALYZED);
        vault.jobs().save(job);
        return job;
    }

    public void evidence() {
        vault.evidence().save(anEvidence().skill("Java").build());
        vault.evidence().save(anEvidence().project("Java Developer: Java").build());
    }
}
