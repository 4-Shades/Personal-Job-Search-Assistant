package jobassistant.domain.application;

import java.util.Objects;

/** The SHA-256 of everything in a package, in hexadecimal. Equal only for the same package, unchanged. */
public record PackageHash(String value) {

    public PackageHash {
        if (!Objects.requireNonNull(value, "value").matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Not a SHA-256 value");
        }
    }
}
