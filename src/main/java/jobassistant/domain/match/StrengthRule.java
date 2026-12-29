package jobassistant.domain.match;

import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.job.JobRequirement;

/**
 * How strongly one evidence item supports one requirement (assumption A6, refined in decision
 * 0011). An exact name is always Strong. What similarity can add depends on the requirement:
 *
 * <ul>
 *   <li>A skill is a description, so similar wording counts: Strong from {@value #SKILL_STRONG},
 *       Partial from {@value #SKILL_PARTIAL}.</li>
 *   <li>A technology is a name. Different names score high (Golang and Python: 0.75), so
 *       similarity alone is never Strong, and Partial only for near-identical names such as
 *       Postgres and PostgreSQL. The name without the required version is also Partial.</li>
 *   <li>A qualification is supported only by education and certifications, and by similarity at
 *       most Partial, so that a missing one is not hidden (SRS-32).</li>
 * </ul>
 */
public final class StrengthRule {

    static final double SKILL_STRONG = 0.75;
    static final double SKILL_PARTIAL = 0.66;
    static final double TECHNOLOGY_PARTIAL = 0.85;
    static final double QUALIFICATION_PARTIAL = 0.70;

    private StrengthRule() {
    }

    /** @param similarity cosine similarity of the two texts, from the embedding model of decision 0002 */
    public static MatchStrength strength(JobRequirement requirement, EvidenceItem evidence, double similarity) {
        boolean named = ExactName.in(requirement.text(), evidence.text());
        return switch (requirement.category()) {
            case SKILL -> named || similarity >= SKILL_STRONG ? MatchStrength.STRONG
                    : partialIf(similarity >= SKILL_PARTIAL);
            case TECHNOLOGY -> named ? MatchStrength.STRONG
                    : partialIf(similarity >= TECHNOLOGY_PARTIAL
                            || ExactName.in(ExactName.withoutVersion(requirement.text()), evidence.text()));
            case QUALIFICATION -> !isCredential(evidence.type()) ? MatchStrength.MISSING
                    : named ? MatchStrength.STRONG : partialIf(similarity >= QUALIFICATION_PARTIAL);
        };
    }

    private static MatchStrength partialIf(boolean similarEnough) {
        return similarEnough ? MatchStrength.PARTIAL : MatchStrength.MISSING;
    }

    private static boolean isCredential(EvidenceType type) {
        return type == EvidenceType.EDUCATION || type == EvidenceType.CERTIFICATION;
    }
}
