package jobassistant.app.analysis;

import java.util.Objects;
import java.util.Optional;
import java.util.function.IntConsumer;
import java.util.function.UnaryOperator;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.RequirementReader;
import jobassistant.app.port.RequirementReader.Reply;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;

/**
 * Turns a job's description into typed requirements (SRS-21). Invalid output is retried up to two
 * times, then the job is flagged for manual review (SRS-23, assumption A3).
 *
 * <p>The model is called outside any transaction, because a call can take a minute. The job is
 * read again before saving, so changes made meanwhile are kept.
 */
public final class AnalyzeJob {

    /** The first try and two retries (A3). */
    public static final int MAX_ATTEMPTS = 3;

    private final Transactions transactions;
    private final JobRepository jobs;
    private final SettingsRepository settings;
    private final RequirementReader reader;

    public AnalyzeJob(Transactions transactions, JobRepository jobs, SettingsRepository settings,
            RequirementReader reader) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    public AnalysisOutcome analyze(JobId id) {
        return analyze(id, attempt -> { });
    }

    /** @param onAttempt told the number of each attempt before it starts, for progress (SRS-70) */
    public AnalysisOutcome analyze(JobId id, IntConsumer onAttempt) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(onAttempt, "onAttempt");
        Optional<Job> job = transactions.inTransaction(() -> jobs.findById(id));
        if (job.isEmpty()) {
            return new AnalysisOutcome.JobGone();
        }
        OllamaEndpoint endpoint = transactions.inTransaction(settings::ollamaEndpoint);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            onAttempt.accept(attempt);
            Reply reply;
            try {
                reply = reader.read(endpoint, job.get().description(), attempt);
            } catch (LlmUnavailableException e) {
                return new AnalysisOutcome.LlmUnavailable(e.getMessage());
            }
            if (reply instanceof Reply.Valid valid) {
                return save(id, current -> current.analyzed(valid.analysis()))
                        .<AnalysisOutcome>map(saved -> new AnalysisOutcome.Analyzed(saved,
                                valid.wholeDescription(), valid.instructionsLeftOut()))
                        .orElseGet(AnalysisOutcome.JobGone::new);
            }
        }
        return save(id, current -> current.withRequirements(current.requirements(), AnalysisState.NEEDS_REVIEW))
                .<AnalysisOutcome>map(AnalysisOutcome.NeedsReview::new)
                .orElseGet(AnalysisOutcome.JobGone::new);
    }

    /** Changes the job as it is stored now; empty if it was deleted meanwhile. */
    private Optional<Job> save(JobId id, UnaryOperator<Job> change) {
        return transactions.inTransaction(() -> jobs.findById(id).map(current -> {
            Job changed = change.apply(current);
            jobs.save(changed);
            return changed;
        }));
    }
}
