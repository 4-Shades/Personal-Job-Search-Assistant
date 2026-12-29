package jobassistant.domain.match;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import jobassistant.domain.job.JobRequirement;

/**
 * One requirement with the evidence behind it, strongest first (SRS-31).
 *
 * @param evidence    Verified items; only these decide the strength (SRS-27)
 * @param unconfirmed Inferred items that would support the requirement if the user confirmed them
 * @param profile     degrees and certifications the user entered in the profile, strongest first
 */
public record RequirementMatch(JobRequirement requirement, List<EvidenceMatch> evidence,
        List<EvidenceMatch> unconfirmed, List<ProfileMatch> profile) {

    public RequirementMatch {
        Objects.requireNonNull(requirement, "requirement");
        evidence = List.copyOf(evidence);
        unconfirmed = List.copyOf(unconfirmed);
        profile = List.copyOf(profile);
        if (!evidence.stream().allMatch(match -> match.item().isVerified())) {
            throw new IllegalArgumentException("Only Verified evidence counts (SRS-27)");
        }
    }

    /** Without anything from the profile. */
    public RequirementMatch(JobRequirement requirement, List<EvidenceMatch> evidence,
            List<EvidenceMatch> unconfirmed) {
        this(requirement, evidence, unconfirmed, List.of());
    }

    /** The strength of the best Verified evidence or profile entry, or Missing without any. */
    public MatchStrength strength() {
        return Stream.concat(evidence.stream().map(EvidenceMatch::strength),
                profile.stream().map(ProfileMatch::strength)).min(Comparator.naturalOrder())
                .orElse(MatchStrength.MISSING);
    }

    /** True for a required item without evidence, which must be shown prominently (SRS-32). */
    public boolean missingRequired() {
        return requirement.required() && strength() == MatchStrength.MISSING;
    }
}
