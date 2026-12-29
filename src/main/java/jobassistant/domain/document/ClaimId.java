package jobassistant.domain.document;

import java.util.Objects;
import java.util.UUID;

/** Identifies a claim across edits. */
public record ClaimId(UUID value) {

    public ClaimId {
        Objects.requireNonNull(value, "value");
    }

    public static ClaimId random() {
        return new ClaimId(UUID.randomUUID());
    }
}
