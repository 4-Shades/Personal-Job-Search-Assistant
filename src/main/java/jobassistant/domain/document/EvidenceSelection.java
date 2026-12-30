package jobassistant.domain.document;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.match.EvidenceMatch;
import jobassistant.domain.match.MatchStrength;
import jobassistant.domain.match.ProjectFit;
import jobassistant.domain.match.RequirementMatch;
import jobassistant.domain.profile.CandidateProfile;

/**
 * The Verified evidence for one job's documents, most relevant first (SRS-34). An item is more
 * relevant the more requirements it supports; required ones and Strong matches count double. Items
 * that support nothing the job asks for fill the space that is left, in the order they were added.
 *
 * <p>Education and certification items are not selected: those sections come from the profile
 * alone (SRS-37).
 */
public record EvidenceSelection(List<EvidenceItem> experience, List<EvidenceItem> projects,
        List<EvidenceItem> skills, List<EvidenceItem> forLetter) {

    static final int MAX_EXPERIENCE = 8;
    static final int MAX_PROJECTS = 6;
    static final int MAX_SKILLS = 20;
    static final int MAX_LETTER = 5;
    private static final int MIN_LETTER = 3;

    public EvidenceSelection {
        experience = List.copyOf(experience);
        projects = List.copyOf(projects);
        skills = List.copyOf(skills);
        forLetter = List.copyOf(forLetter);
    }

    /** @param profile an item that names one of its fields is not used in a letter (SRS-37) */
    public static EvidenceSelection forJob(List<RequirementMatch> requirements, List<ProjectFit> projects,
            Collection<EvidenceItem> evidence, CandidateProfile profile) {
        Map<EvidenceId, Double> relevance = new HashMap<>();
        for (RequirementMatch match : requirements) {
            for (EvidenceMatch support : match.evidence()) {
                double points = (match.requirement().required() ? 2 : 1)
                        * (support.strength() == MatchStrength.STRONG ? 2 : 1);
                relevance.merge(support.item().id(), points, Double::sum);
            }
        }
        Set<EvidenceId> supporting = Set.copyOf(relevance.keySet());
        // Similarity to the role only decides between projects that support the same requirements.
        projects.forEach(fit -> relevance.merge(fit.project().id(), Math.clamp(fit.similarity(), 0, 1), Double::sum));

        Set<String> texts = new HashSet<>();
        List<EvidenceItem> ordered = evidence.stream().filter(EvidenceItem::isVerified)
                .sorted(Comparator.comparingDouble((EvidenceItem item) ->
                        relevance.getOrDefault(item.id(), 0.0)).reversed())
                .filter(item -> texts.add(item.text().toLowerCase(Locale.ROOT)))
                .toList();
        return new EvidenceSelection(of(ordered, EvidenceType.EXPERIENCE, MAX_EXPERIENCE),
                of(ordered, EvidenceType.PROJECT, MAX_PROJECTS), of(ordered, EvidenceType.SKILL, MAX_SKILLS),
                forLetter(ordered.stream().filter(item -> !ResumeAssembler.namesField(item, profile)).toList(),
                        supporting));
    }

    /**
     * What supports a requirement, work done before names of skills. Other items only make up the
     * numbers, so that a letter for a distant job is not a single sentence.
     */
    private static List<EvidenceItem> forLetter(List<EvidenceItem> ordered, Set<EvidenceId> supporting) {
        List<EvidenceItem> letter = new ArrayList<>(ordered.stream().filter(item ->
                item.type() != EvidenceType.EDUCATION && item.type() != EvidenceType.CERTIFICATION).toList());
        letter.sort(Comparator.comparing((EvidenceItem item) -> !supporting.contains(item.id()))
                .thenComparing(item -> item.type() == EvidenceType.SKILL));
        long relevant = letter.stream().filter(item -> supporting.contains(item.id())).count();
        return letter.stream().limit(Math.clamp(relevant, MIN_LETTER, MAX_LETTER)).toList();
    }

    public boolean isEmpty() {
        return experience.isEmpty() && projects.isEmpty() && skills.isEmpty();
    }

    /** The items shown as bullets, which may be reworded. Skills are listed as they are. */
    public List<EvidenceItem> bullets() {
        return Stream.concat(experience.stream(), projects.stream()).toList();
    }

    private static List<EvidenceItem> of(List<EvidenceItem> ordered, EvidenceType type, int limit) {
        return ordered.stream().filter(item -> item.type() == type).limit(limit).toList();
    }
}
