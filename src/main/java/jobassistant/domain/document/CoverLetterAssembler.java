package jobassistant.domain.document;

import java.util.Comparator;
import java.util.List;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.MatchStrength;
import jobassistant.domain.match.RequirementMatch;

/**
 * Puts a cover letter together (SRS-35). The role and company come from the job, in fixed
 * sentences, so the model cannot misname them; everything about the candidate is a claim.
 */
public final class CoverLetterAssembler {

    static final String CLOSING = "Thank you for considering my application. I would welcome the chance to talk"
            + " about the position.";

    private static final int MAX_NAMED = 4;

    private CoverLetterAssembler() {
    }

    /** @param requirements the job's requirements with their evidence, to name what the posting asks for */
    public static DocumentBody assemble(Job job, List<RequirementMatch> requirements, List<Claim> claims) {
        String opening = "Dear Hiring Manager,\nI am applying for the "
                + job.title().map(title -> "position of " + title).orElse("position you advertised")
                + job.company().map(company -> " at " + company).orElse("") + "." + asked(requirements);
        return new DocumentBody(DocumentKind.COVER_LETTER, opening, List.of(),
                claims.stream().map(claim -> new SectionClaim(Section.LETTER, claim)).toList(), CLOSING);
    }

    /** States what the job asks for, not that I have it. Only items I have Strong evidence for are worth naming. */
    private static String asked(List<RequirementMatch> requirements) {
        List<String> names = requirements.stream()
                .filter(match -> match.requirement().category() != RequirementCategory.QUALIFICATION)
                .filter(match -> !match.evidence().isEmpty() && match.strength() == MatchStrength.STRONG)
                .sorted(Comparator.comparing(match -> !match.requirement().required()))
                .map(match -> match.requirement().text()).distinct().limit(MAX_NAMED).toList();
        if (names.isEmpty()) {
            return "";
        }
        String list = names.size() == 1 ? names.getFirst()
                : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
        return " Your posting asks for " + list + ". This is the part of my background closest to it.";
    }
}
