package jobassistant.domain.source;

import java.util.Objects;
import java.util.UUID;

/** Identifies a job source in the list. */
public record SourceId(UUID value) {

    public SourceId {
        Objects.requireNonNull(value, "value");
    }

    public static SourceId random() {
        return new SourceId(UUID.randomUUID());
    }
}
