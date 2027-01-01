package jobassistant.ui.jobs;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.Executor;
import jobassistant.app.analysis.AnalyzeJob;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.jobs.ManageJobs;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.app.matching.ScoreJobs;
import jobassistant.app.port.RequirementReader;
import jobassistant.app.port.VaultSession;
import jobassistant.infra.index.InMemoryEvidenceIndex;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.SteppingClock;

/** The Jobs tab's view model over a vault in memory. Every executor can be replaced by a test. */
final class JobsFixture {

    static final ZoneId MANILA = ZoneId.of("Asia/Manila");

    final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    RequirementReader reader = (endpoint, description, attempt) -> {
        throw new AssertionError("Only Analyze may call the model");
    };
    Executor background = Runnable::run;
    Executor scoringExecutor = Runnable::run;
    boolean embeddingFails;
    // 2026-12-29 23:30 UTC is already 2026-12-30 in Manila: the date found is the user's today.
    private final Clock clock = new SteppingClock(Instant.parse("2026-12-29T23:30:00Z"), MANILA);
    private final HashEmbeddingModel embedding = new HashEmbeddingModel();

    final JobsViewModel model = new JobsViewModel(
            new ManageJobs(vault.transactions(), vault.jobs(), vault.duplicates(), vault.documentVersions(),
                    vault.applications()),
            new JobIntake(vault.transactions(), vault.jobs(), vault.duplicates(), clock),
            new AnalyzeJob(vault.transactions(), vault.jobs(), vault.settings(),
                    (endpoint, description, attempt) -> reader.read(endpoint, description, attempt))::analyze,
            work -> background.execute(work),
            new ScoreJobs(vault.transactions(), vault.jobs(),
                    new MatchEvidence(vault.transactions(), vault.evidence(), new InMemoryEvidenceIndex(texts -> {
                        if (embeddingFails) {
                            throw new IllegalStateException("no native library");
                        }
                        return embedding.embedAll(texts);
                    })), vault.profile(), vault.targets(), vault.settings(), clock),
            work -> scoringExecutor.execute(work), Runnable::run, MANILA);
}
