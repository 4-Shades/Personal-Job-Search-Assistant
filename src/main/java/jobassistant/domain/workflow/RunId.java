package jobassistant.domain.workflow;

import java.util.Objects;
import java.util.UUID;

/** Identifies a workflow run. */
public record RunId(UUID value) {

    public RunId {
        Objects.requireNonNull(value, "value");
    }

    public static RunId random() {
        return new RunId(UUID.randomUUID());
    }
}
