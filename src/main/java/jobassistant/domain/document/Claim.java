package jobassistant.domain.document;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import jobassistant.domain.evidence.EvidenceId;

/**
 * One statement about the candidate in a generated document, with the evidence it relies on
 * (SRS-36). Employers, titles, dates, education and certifications are not claims: they are copied
 * from the profile (SRS-37).
 */
public record Claim(ClaimId id, String text, Set<EvidenceId> evidence) {

    public static final int MAX_LENGTH = 2_000;

    public Claim {
        Objects.requireNonNull(id, "id");
        text = text.strip();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("A claim must not be blank");
        }
        if (text.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("A claim must not be longer than " + MAX_LENGTH + " characters");
        }
        evidence = Set.copyOf(evidence);
    }

    /** The same claim in other words, linked to the same evidence. It must be checked again (SRS-41). */
    public Claim withText(String newText) {
        return new Claim(id, newText, evidence);
    }

    /** The same claim relying on this item too, or no longer. It must be checked again. */
    public Claim withLink(EvidenceId item, boolean linked) {
        Set<EvidenceId> links = new HashSet<>(evidence);
        if (linked) {
            links.add(item);
        } else {
            links.remove(item);
        }
        return new Claim(id, text, links);
    }
}
