package jobassistant.app.matching;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import jobassistant.app.port.EvidenceIndex;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.EvidenceMatch;
import jobassistant.domain.match.FactorRules;
import jobassistant.domain.match.MatchStrength;
import jobassistant.domain.match.ProfileMatch;
import jobassistant.domain.match.ProjectFit;
import jobassistant.domain.match.RequirementMatch;
import jobassistant.domain.match.StrengthRule;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.StructuredField;

/**
 * Finds the evidence behind each requirement of a job (SRS-31).
 *
 * <p>Every call first brings the index in line with the vault. So an edited or deleted item can
 * never be retrieved in its old form (SRS-11), whichever use case changed it and even if its
 * transaction was rolled back. Only new and changed texts are embedded, so this is quick.
 */
public final class MatchEvidence {

    /** Enough to explain a match without listing the whole knowledge base. */
    static final int MAX_SHOWN = 3;

    private static final Comparator<EvidenceMatch> STRONGEST_FIRST = Comparator.comparing(EvidenceMatch::strength)
            .thenComparing(Comparator.comparingDouble(EvidenceMatch::similarity).reversed());

    private final Transactions transactions;
    private final EvidenceRepository evidence;
    private final EvidenceIndex index;
    /** Matches found with {@link #knownBasis}, so that changing weights or one job repeats no search. */
    private final Map<JobRequirement, RequirementMatch> known = new HashMap<>();
    private Basis knownBasis;

    public MatchEvidence(Transactions transactions, EvidenceRepository evidence, EvidenceIndex index) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.evidence = Objects.requireNonNull(evidence, "evidence");
        this.index = Objects.requireNonNull(index, "index");
    }

    /** Fills the index from the vault, so the first match after unlocking is quick too (SRS-78). */
    public synchronized void rebuildIndex() {
        index.update(transactions.inTransaction(evidence::findAll));
    }

    /**
     * What one job was matched with.
     *
     * @param requirements one per requirement, in the order of the job's requirements
     * @param projects     the Verified projects, compared with the job's role
     */
    public record Found(Job job, List<RequirementMatch> requirements, List<ProjectFit> projects) {
    }

    /**
     * Matches the jobs, in order. The index is brought up to date once for all of them.
     *
     * @param profile its degrees and certifications also support qualifications
     * @param today   the current month, for what has expired or is not finished
     */
    public synchronized List<Found> matchAll(List<Job> jobs, CandidateProfile profile, YearMonth today) {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(today, "today");
        List<EvidenceItem> items = transactions.inTransaction(evidence::findAll);
        index.update(items);
        Basis basis = new Basis(items, profile, today);
        if (!basis.equals(knownBasis)) {
            known.clear();
            knownBasis = basis;
        }
        return jobs.stream().map(job -> new Found(job,
                job.requirements().stream().map(requirement -> known.computeIfAbsent(requirement,
                        wanted -> match(wanted, profile, today))).toList(),
                projects(job))).toList();
    }

    private RequirementMatch match(JobRequirement requirement, CandidateProfile profile, YearMonth today) {
        return new RequirementMatch(requirement,
                supporting(requirement, EvidenceStatus.VERIFIED),
                supporting(requirement, EvidenceStatus.INFERRED),
                fromProfile(requirement, profile, today));
    }

    private List<ProfileMatch> fromProfile(JobRequirement requirement, CandidateProfile profile, YearMonth today) {
        if (requirement.category() != RequirementCategory.QUALIFICATION) {
            return List.of();
        }
        List<ProfileMatch> matches = new ArrayList<>();
        for (StructuredField field : profile.fields()) {
            MatchStrength strength = StrengthRule.strength(requirement, field,
                    index.similarity(requirement.text(), StrengthRule.nameOf(field)), today);
            if (strength != MatchStrength.MISSING) {
                matches.add(new ProfileMatch(field, strength));
            }
        }
        matches.sort(Comparator.comparing(ProfileMatch::strength));
        return matches.stream().limit(MAX_SHOWN).toList();
    }

    private List<ProjectFit> projects(Job job) {
        return FactorRules.role(job).stream()
                .flatMap(role -> index.search(role, EvidenceStatus.VERIFIED).stream())
                .filter(hit -> hit.item().type() == EvidenceType.PROJECT)
                .map(hit -> new ProjectFit(hit.item(), hit.similarity()))
                .toList();
    }

    private List<EvidenceMatch> supporting(JobRequirement requirement, EvidenceStatus status) {
        return index.search(requirement.text(), status).stream()
                .map(hit -> new Candidate(hit, StrengthRule.strength(requirement, hit.item(), hit.similarity())))
                .filter(candidate -> candidate.strength() != MatchStrength.MISSING)
                .map(candidate -> new EvidenceMatch(candidate.hit().item(), candidate.strength(),
                        candidate.hit().similarity()))
                .sorted(STRONGEST_FIRST)
                .limit(MAX_SHOWN)
                .toList();
    }

    /** What a match depends on, besides the requirement. */
    private record Basis(List<EvidenceItem> items, CandidateProfile profile, YearMonth today) {
    }

    private record Candidate(EvidenceIndex.Hit hit, MatchStrength strength) {
    }
}
