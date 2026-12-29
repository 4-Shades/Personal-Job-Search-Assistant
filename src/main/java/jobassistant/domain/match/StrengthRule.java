package jobassistant.domain.match;

import java.time.YearMonth;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;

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

    /**
     * How strongly a profile entry supports a qualification; nothing else is supported by one. An
     * expired certification does not count, and a degree in progress is at most Partial.
     *
     * @param similarity between the requirement and {@link #nameOf} the entry
     */
    public static MatchStrength strength(JobRequirement requirement, StructuredField field, double similarity,
            YearMonth today) {
        if (requirement.category() != RequirementCategory.QUALIFICATION) {
            return MatchStrength.MISSING;
        }
        boolean held = switch (field) {
            case Certification certification -> !certification.issued().isAfter(today)
                    && certification.expires().filter(today::isAfter).isEmpty();
            case Education education -> !education.start().isAfter(today);
            case Employment employment -> false;
        };
        if (!held) {
            return MatchStrength.MISSING;
        }
        boolean named = ExactName.in(requirement.text(), nameOf(field));
        boolean completed = !(field instanceof Education education)
                || education.end().filter(end -> !end.isAfter(today)).isPresent();
        return named && completed ? MatchStrength.STRONG : partialIf(named || similarity >= QUALIFICATION_PARTIAL);
    }

    /** The degree, certification or job title, without the institution, issuer or employer. */
    public static String nameOf(StructuredField field) {
        return switch (field) {
            case Certification certification -> certification.name();
            case Education education -> education.qualification();
            case Employment employment -> employment.title();
        };
    }

    private static MatchStrength partialIf(boolean similarEnough) {
        return similarEnough ? MatchStrength.PARTIAL : MatchStrength.MISSING;
    }

    private static boolean isCredential(EvidenceType type) {
        return type == EvidenceType.EDUCATION || type == EvidenceType.CERTIFICATION;
    }
}
