package jobassistant.domain.match;

import java.util.Objects;
import jobassistant.domain.evidence.EvidenceItem;

/** An evidence item that supports a requirement, strongly or partly (SRS-31). */
public record EvidenceMatch(EvidenceItem item, MatchStrength strength, double similarity) {

    public EvidenceMatch {
        Objects.requireNonNull(item, "item");
        if (strength != MatchStrength.STRONG && strength != MatchStrength.PARTIAL) {
            throw new IllegalArgumentException("Matching evidence is Strong or Partial");
        }
    }
}
