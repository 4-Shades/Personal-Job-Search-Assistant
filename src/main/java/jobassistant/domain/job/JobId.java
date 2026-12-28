package jobassistant.domain.job;

import java.util.Objects;
import java.util.UUID;

/** Identifies a stored job. */
public record JobId(UUID value) {

    public JobId {
        Objects.requireNonNull(value, "value");
    }

    public static JobId random() {
        return new JobId(UUID.randomUUID());
    }
}
