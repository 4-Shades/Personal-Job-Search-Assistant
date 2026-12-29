package jobassistant.domain.match;

import java.util.List;
import java.util.Objects;
import jobassistant.domain.job.JobRequirement;

/**
 * One requirement with the evidence behind it, strongest first (SRS-31).
 *
 * @param evidence    Verified items; only these decide the strength (SRS-27)
 * @param unconfirmed Inferred items that would support the requirement if the user confirmed them
 */
public record RequirementMatch(JobRequirement requirement, List<EvidenceMatch> evidence,
        List<EvidenceMatch> unconfirmed) {

    public RequirementMatch {
        Objects.requireNonNull(requirement, "requirement");
        evidence = List.copyOf(evidence);
        unconfirmed = List.copyOf(unconfirmed);
        if (!evidence.stream().allMatch(match -> match.item().isVerified())) {
            throw new IllegalArgumentException("Only Verified evidence counts (SRS-27)");
        }
    }

    /** The strength of the best Verified evidence, or Missing without any. */
    public MatchStrength strength() {
        return evidence.isEmpty() ? MatchStrength.MISSING : evidence.getFirst().strength();
    }

    /** True for a required item without evidence, which must be shown prominently (SRS-32). */
    public boolean missingRequired() {
        return requirement.required() && strength() == MatchStrength.MISSING;
    }
}
