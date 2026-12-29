package jobassistant.app.matching;

import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.ProfileRepository;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.TargetsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.match.FactorBreakdown;
import jobassistant.domain.match.FactorRules;
import jobassistant.domain.match.JobScore;
import jobassistant.domain.match.MatchScorer;
import jobassistant.domain.match.Weights;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.JobTargets;

/**
 * Scores every analyzed job (SRS-26) with the evidence, profile, targets and weights as they are in
 * the vault now. Scores are computed, never stored, so none can be out of date.
 */
public final class ScoreJobs {

    private record Inputs(List<Job> jobs, CandidateProfile profile, JobTargets targets, Weights weights) {
    }

    private final Transactions transactions;
    private final JobRepository jobs;
    private final MatchEvidence matching;
    private final ProfileRepository profiles;
    private final TargetsRepository targets;
    private final SettingsRepository settings;
    private final Clock clock;

    public ScoreJobs(Transactions transactions, JobRepository jobs, MatchEvidence matching,
            ProfileRepository profiles, TargetsRepository targets, SettingsRepository settings, Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.matching = Objects.requireNonNull(matching, "matching");
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.targets = Objects.requireNonNull(targets, "targets");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** One score per analyzed job, in the order found. */
    public List<JobScore> scoreAll() {
        Inputs inputs = transactions.inTransaction(() -> new Inputs(
                jobs.findAll().stream().filter(job -> job.analysisState() == AnalysisState.ANALYZED).toList(),
                profiles.load(), targets.load(), settings.weights()));
        if (inputs.jobs().isEmpty()) {
            return List.of();
        }
        YearMonth today = YearMonth.now(clock);
        MatchScorer scorer = new MatchScorer(inputs.weights());
        return matching.matchAll(inputs.jobs(), inputs.profile(), today).stream().map(found -> {
            FactorBreakdown breakdown = FactorRules.evaluate(found.job(), found.requirements(), found.projects(),
                    inputs.profile(), inputs.targets(), today);
            return new JobScore(found.job(), found.requirements(), breakdown, scorer.score(breakdown.values()));
        }).toList();
    }
}
