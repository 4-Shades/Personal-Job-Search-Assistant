package jobassistant.domain.application;

import java.util.Objects;
import java.util.UUID;

/** Identifies one saved version of a document (SRS-44). */
public record DocumentVersionId(UUID value) {

    public DocumentVersionId {
        Objects.requireNonNull(value, "value");
    }

    public static DocumentVersionId random() {
        return new DocumentVersionId(UUID.randomUUID());
    }
}
