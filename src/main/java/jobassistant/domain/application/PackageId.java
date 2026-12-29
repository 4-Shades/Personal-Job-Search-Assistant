package jobassistant.domain.application;

import java.util.Objects;
import java.util.UUID;

/** Identifies an application package across changes. */
public record PackageId(UUID value) {

    public PackageId {
        Objects.requireNonNull(value, "value");
    }

    public static PackageId random() {
        return new PackageId(UUID.randomUUID());
    }
}
