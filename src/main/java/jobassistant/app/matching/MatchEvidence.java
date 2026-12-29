package jobassistant.app.matching;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import jobassistant.app.port.EvidenceIndex;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.match.EvidenceMatch;
import jobassistant.domain.match.MatchStrength;
import jobassistant.domain.match.RequirementMatch;
import jobassistant.domain.match.StrengthRule;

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

    public MatchEvidence(Transactions transactions, EvidenceRepository evidence, EvidenceIndex index) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.evidence = Objects.requireNonNull(evidence, "evidence");
        this.index = Objects.requireNonNull(index, "index");
    }

    /** Fills the index from the vault, so the first match after unlocking is quick too (SRS-78). */
    public synchronized void rebuildIndex() {
        index.update(transactions.inTransaction(evidence::findAll));
    }

    /** One match per requirement, in the order of the job's requirements. */
    public synchronized List<RequirementMatch> match(Job job) {
        Objects.requireNonNull(job, "job");
        rebuildIndex();
        return job.requirements().stream()
                .map(requirement -> new RequirementMatch(requirement,
                        supporting(requirement, EvidenceStatus.VERIFIED),
                        supporting(requirement, EvidenceStatus.INFERRED)))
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

    private record Candidate(EvidenceIndex.Hit hit, MatchStrength strength) {
    }
}
