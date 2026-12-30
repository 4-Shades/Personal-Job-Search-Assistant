package jobassistant.domain.document;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.match.ExactName;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;

/** Puts a resume together from the profile's fields, copied as they are, and one claim per evidence item. */
public final class ResumeAssembler {

    private ResumeAssembler() {
    }

    /**
     * @param wording other words for some of the items; an item without any keeps its own
     * @param today   the current month: certifications that are not valid then are left out
     */
    public static DocumentBody assemble(CandidateProfile profile, EvidenceSelection selection,
            Map<EvidenceId, String> wording, YearMonth today) {
        List<SectionClaim> claims = new ArrayList<>();
        add(claims, Section.EXPERIENCE, selection.experience(), wording);
        add(claims, Section.PROJECTS, selection.projects(), wording);
        add(claims, Section.SKILLS, selection.skills(), Map.of());
        return new DocumentBody(DocumentKind.RESUME, "", fields(profile, today), claims, "");
    }

    /** The profile's fields as a resume shows them: newest first, without certifications not valid today. */
    public static List<StructuredField> fields(CandidateProfile profile, YearMonth today) {
        List<StructuredField> fields = new ArrayList<>();
        profile.employments().stream().sorted(Comparator.comparing(Employment::start).reversed()).forEach(fields::add);
        profile.education().stream().sorted(Comparator.comparing(Education::start).reversed()).forEach(fields::add);
        profile.certifications().stream().filter(certification -> certification.isValidIn(today))
                .sorted(Comparator.comparing(Certification::issued).reversed()).forEach(fields::add);
        return fields;
    }

    /**
     * Whether the item names an employer, title, school, degree or certification of the profile. Such
     * an item keeps its own words, so that no structured value is given to the model to rewrite (SRS-37).
     */
    public static boolean namesField(EvidenceItem item, CandidateProfile profile) {
        return profile.fields().stream().flatMap(field -> switch (field) {
            case Employment job -> Stream.of(job.employer(), job.title());
            case Education study -> Stream.of(study.institution(), study.qualification());
            case Certification held -> Stream.of(held.name(), held.issuer());
        }).anyMatch(name -> ExactName.in(name, item.text()));
    }

    private static void add(List<SectionClaim> claims, Section section, List<EvidenceItem> items,
            Map<EvidenceId, String> wording) {
        for (EvidenceItem item : items) {
            String text = wording.getOrDefault(item.id(), item.text());
            claims.add(new SectionClaim(section, new Claim(ClaimId.random(), oneLine(text), Set.of(item.id()))));
        }
    }

    /** Evidence can have several lines and be longer than a claim may be. */
    private static String oneLine(String text) {
        String line = text.strip().replaceAll("\\s+", " ");
        if (line.length() <= Claim.MAX_LENGTH) {
            return line;
        }
        int end = line.lastIndexOf(' ', Claim.MAX_LENGTH);
        return line.substring(0, end > 0 ? end : Claim.MAX_LENGTH);
    }
}
