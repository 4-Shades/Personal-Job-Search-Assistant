package jobassistant.domain.document;

import java.time.YearMonth;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.CandidateProfile;

/**
 * What claims are checked against.
 *
 * @param evidence     the stored items; a link to any other id points to deleted evidence
 * @param profile      the structured fields the user entered
 * @param watchedNames names a claim may use only if supported, however they are written: known
 *                     technologies, and what the job asks for
 * @param today        the current month
 */
public record ClaimFacts(Map<EvidenceId, EvidenceItem> evidence, CandidateProfile profile, Set<String> watchedNames,
        YearMonth today) {

    public ClaimFacts {
        evidence = Map.copyOf(evidence);
        Objects.requireNonNull(profile, "profile");
        watchedNames = Set.copyOf(watchedNames);
        Objects.requireNonNull(today, "today");
    }

    public static ClaimFacts of(Collection<EvidenceItem> evidence, CandidateProfile profile, Set<String> watchedNames,
            YearMonth today) {
        return new ClaimFacts(evidence.stream().collect(Collectors.toMap(EvidenceItem::id, item -> item)), profile,
                watchedNames, today);
    }

    /** The part of the facts this claim's check depends on: while it is equal, so is the result. */
    ClaimFacts relevantTo(Claim claim) {
        Map<EvidenceId, EvidenceItem> linked = new HashMap<>(evidence);
        linked.keySet().retainAll(claim.evidence());
        return new ClaimFacts(linked, profile, watchedNames, today);
    }
}
