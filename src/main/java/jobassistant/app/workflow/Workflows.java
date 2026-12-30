package jobassistant.app.workflow;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import jobassistant.app.analysis.AnalysisOutcome;
import jobassistant.app.analysis.AnalyzeJob;
import jobassistant.app.discovery.DiscoverJobs;
import jobassistant.app.discovery.DiscoveryRun;
import jobassistant.app.discovery.SourceOutcome;
import jobassistant.app.discovery.SourceReport;
import jobassistant.app.document.GenerateDocuments;
import jobassistant.app.document.GenerationOutcome;
import jobassistant.app.matching.ScoreJobs;
import jobassistant.app.port.DocumentVersions;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.match.JobScore;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;

/**
 * Runs the workflows, for one job when the user asks for it and over everything that is waiting
 * otherwise (SRS-60). Every run is recorded (SRS-64).
 *
 * <p>A run looks for what is still to be done instead of repeating a list, so a retry never repeats
 * what a failed run had saved (SRS-65): discovery drops jobs that are stored, analysis takes only jobs
 * that are not analyzed, and documents are written only for jobs that have none.
 */
public final class Workflows {

    /** A job needs this score before documents are drafted for it without being asked for. */
    public static final double DOCUMENTS_FROM_SCORE = 70;
    /** The most jobs one run drafts documents for, best first. */
    public static final int DOCUMENTS_PER_RUN = 3;

    private final RunRecorder recorder;
    private final DiscoverJobs discover;
    private final AnalyzeJob analyze;
    private final GenerateDocuments generate;
    private final ScoreJobs score;
    private final Transactions transactions;
    private final JobRepository jobs;
    private final DocumentVersions documents;
    private final ModelTurn model;
    private final Clock clock;

    public Workflows(RunRecorder recorder, DiscoverJobs discover, AnalyzeJob analyze, GenerateDocuments generate,
            ScoreJobs score, Transactions transactions, JobRepository jobs, DocumentVersions documents,
            ModelTurn model, Clock clock) {
        this.recorder = Objects.requireNonNull(recorder, "recorder");
        this.discover = Objects.requireNonNull(discover, "discover");
        this.analyze = Objects.requireNonNull(analyze, "analyze");
        this.generate = Objects.requireNonNull(generate, "generate");
        this.score = Objects.requireNonNull(score, "score");
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.documents = Objects.requireNonNull(documents, "documents");
        this.model = Objects.requireNonNull(model, "model");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Discovery started by the user, with the report of each source. */
    public DiscoveryRun discover() {
        return forUser(Workflow.DISCOVERY, Optional.empty(), discover::run, Workflows::result);
    }

    /** The analysis of one job, started by the user. Call it on the model's executor. */
    public AnalysisOutcome analyze(JobId job, IntConsumer onAttempt) {
        return forUser(Workflow.ANALYSIS, Optional.of(job), () -> analyze.analyze(job, onAttempt),
                outcome -> result(name(job), outcome));
    }

    /** The documents for one job, started by the user. Call it on the model's executor. */
    public GenerationOutcome generate(JobId job, Consumer<GenerateDocuments.Step> onStep) {
        return forUser(Workflow.DOCUMENTS, Optional.of(job), () -> generate.generate(job, onStep),
                outcome -> result(name(job), outcome));
    }

    /** Does everything that is waiting. */
    public WorkflowRun run(Workflow workflow, StartedBy startedBy) {
        return recorder.record(workflow, startedBy, Optional.empty(), switch (workflow) {
            case DISCOVERY -> () -> result(discover.run());
            case ANALYSIS -> this::analyzeWaiting;
            case DOCUMENTS -> this::writeForBestJobs;
        });
    }

    /** Runs a failed run again, for the same job if it was for one. */
    public WorkflowRun retry(WorkflowRun failed) {
        if (!failed.hasFailed()) {
            throw new IllegalArgumentException("Only a failed run can be retried");
        }
        if (failed.job().isEmpty() || failed.workflow() == Workflow.DISCOVERY) {
            return run(failed.workflow(), StartedBy.RETRY);
        }
        JobId job = failed.job().get();
        return recorder.record(failed.workflow(), StartedBy.RETRY, failed.job(), () -> model.take(() ->
                failed.workflow() == Workflow.ANALYSIS ? analyzeAgain(job) : writeAgain(job, failed.startedAt())));
    }

    private <T> T forUser(Workflow workflow, Optional<JobId> job, Supplier<T> work, Function<T, RunResult> judge) {
        AtomicReference<T> outcome = new AtomicReference<>();
        WorkflowRun run = recorder.record(workflow, StartedBy.USER, job, () -> {
            outcome.set(work.get());
            return judge.apply(outcome.get());
        });
        if (outcome.get() == null) {
            throw new RunFailedException(run.message());
        }
        return outcome.get();
    }

    private RunResult analyzeWaiting() {
        List<JobId> waiting = transactions.inTransaction(() -> jobs.findAll().stream()
                .filter(job -> job.analysisState() == AnalysisState.NOT_ANALYZED).map(Job::id).toList());
        int analyzed = 0;
        int review = 0;
        for (JobId job : waiting) {
            // The user may have analyzed or merged it meanwhile.
            AnalysisOutcome outcome = model.take(() -> isWaiting(job) ? analyze.analyze(job)
                    : new AnalysisOutcome.JobGone());
            switch (outcome) {
                case AnalysisOutcome.Analyzed done -> analyzed++;
                case AnalysisOutcome.NeedsReview needsReview -> review++;
                case AnalysisOutcome.JobGone gone -> { }
                case AnalysisOutcome.LlmUnavailable unavailable -> {
                    return RunResult.failure(unavailable.reason() + " Before that: " + analyzed(analyzed, review));
                }
            }
        }
        return RunResult.success(sentence(analyzed(analyzed, review)));
    }

    private static String analyzed(int analyzed, int review) {
        return (analyzed == 0 ? "no jobs" : count(analyzed, "job", "jobs")) + " analyzed"
                + (review == 0 ? "" : ", " + count(review, "job needs", "jobs need") + " manual review") + ".";
    }

    private boolean isWaiting(JobId id) {
        return transactions.inTransaction(() -> jobs.findById(id))
                .filter(job -> job.analysisState() == AnalysisState.NOT_ANALYZED).isPresent();
    }

    private RunResult writeForBestJobs() {
        LocalDate today = LocalDate.now(clock);
        List<JobScore> best = score.scoreAll().stream()
                .filter(found -> found.result().score().orElse(0) >= DOCUMENTS_FROM_SCORE)
                .filter(found -> found.job().deadline().map(last -> !last.isBefore(today)).orElse(true))
                .filter(found -> !hasDocuments(found.job().id()))
                .sorted(Comparator.comparingDouble((JobScore found) -> found.result().score().orElse(0)).reversed())
                .limit(DOCUMENTS_PER_RUN).toList();
        List<String> written = new ArrayList<>();
        for (JobScore found : best) {
            JobId job = found.job().id();
            GenerationOutcome outcome = model.take(() -> hasDocuments(job) ? new GenerationOutcome.JobGone()
                    : generate.generate(job, step -> { }));
            if (outcome instanceof GenerationOutcome.Generated) {
                written.add(name(found.job()));
            } else if (!(outcome instanceof GenerationOutcome.JobGone)) {
                return RunResult.failure(result(name(found.job()), outcome).message() + " Before that: "
                        + written(written));
            }
        }
        return RunResult.success(sentence(written(written)));
    }

    private static String written(List<String> names) {
        return names.isEmpty() ? "no documents written." : "documents written for " + String.join(", ", names) + ".";
    }

    private boolean hasDocuments(JobId job) {
        return !transactions.inTransaction(() -> documents.findByJob(job)).isEmpty();
    }

    /** Never replaces requirements that are there, since the user may have corrected them (SRS-24). */
    private RunResult analyzeAgain(JobId id) {
        Optional<Job> job = transactions.inTransaction(() -> jobs.findById(id));
        if (job.isPresent() && !job.get().requirements().isEmpty()) {
            return RunResult.success(name(job.get()) + " has requirements already, so nothing was changed.");
        }
        return result(name(id), analyze.analyze(id));
    }

    private RunResult writeAgain(JobId id, Instant failedAt) {
        boolean done = transactions.inTransaction(() -> documents.findByJob(id)).stream()
                .anyMatch(version -> !version.createdAt().isBefore(failedAt));
        return done ? RunResult.success(name(id) + " has newer documents already, so none were written.")
                : result(name(id), generate.generate(id, step -> { }));
    }

    private static RunResult result(DiscoveryRun run) {
        List<SourceReport> failed = run.reports().stream()
                .filter(report -> report.outcome() == SourceOutcome.FAILED).toList();
        List<String> told = new ArrayList<>();
        told.add(run.saved() == 0 ? "No new jobs" : count(run.saved(), "new job", "new jobs"));
        run.reports().stream().filter(report -> report.outcome() != SourceOutcome.FETCHED
                && report.outcome() != SourceOutcome.SKIPPED_NOT_PERMITTED)
                .forEach(report -> told.add(report.source() + ": " + report.message()));
        String message = String.join(". ", told);
        return new RunResult(failed.isEmpty(), message);
    }

    private static RunResult result(String job, AnalysisOutcome outcome) {
        return switch (outcome) {
            case AnalysisOutcome.Analyzed done -> RunResult.success(job + ": "
                    + count(done.job().requirements().size(), "requirement", "requirements"));
            case AnalysisOutcome.NeedsReview review -> RunResult.success(job + ": needs manual review");
            case AnalysisOutcome.LlmUnavailable unavailable -> RunResult.failure(job + ": " + unavailable.reason());
            case AnalysisOutcome.JobGone gone -> RunResult.success("The job no longer exists");
        };
    }

    private static RunResult result(String job, GenerationOutcome outcome) {
        return switch (outcome) {
            case GenerationOutcome.Generated done -> RunResult.success(job + ": resume"
                    + (done.letter().isPresent() ? " and cover letter saved" : " saved, no cover letter"));
            case GenerationOutcome.NoEvidence none ->
                    RunResult.failure(job + ": there is no Verified experience, project or skill to write about.");
            case GenerationOutcome.NotAnalyzed not -> RunResult.failure(job + ": it is not analyzed yet.");
            case GenerationOutcome.LlmUnavailable unavailable -> RunResult.failure(job + ": " + unavailable.reason());
            case GenerationOutcome.JobGone gone -> RunResult.success("The job no longer exists");
        };
    }

    private String name(JobId id) {
        return transactions.inTransaction(() -> jobs.findById(id)).map(Workflows::name).orElse("A deleted job");
    }

    private static String name(Job job) {
        return job.title().orElse("Untitled job") + job.company().map(company -> " at " + company).orElse("");
    }

    private static String sentence(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static String count(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }
}
