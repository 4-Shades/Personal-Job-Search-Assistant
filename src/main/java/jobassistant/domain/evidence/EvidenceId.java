package jobassistant.domain.evidence;

import java.util.Objects;
import java.util.UUID;

/** Identifies an evidence item across edits, so the index and claims can refer to it. */
public record EvidenceId(UUID value) {

    public EvidenceId {
        Objects.requireNonNull(value, "value");
    }

    public static EvidenceId random() {
        return new EvidenceId(UUID.randomUUID());
    }
}
