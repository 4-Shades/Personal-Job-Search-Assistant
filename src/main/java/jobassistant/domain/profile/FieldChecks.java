package jobassistant.domain.profile;

import java.time.YearMonth;
import java.util.Objects;
import java.util.Optional;

/** Value checks shared by the structured fields. */
final class FieldChecks {

    private FieldChecks() {
    }

    /** Trimmed, and not blank. */
    static String required(String value, String what) {
        Objects.requireNonNull(value, what);
        String stripped = value.strip();
        if (stripped.isEmpty()) {
            throw new IllegalArgumentException("The " + what + " must not be blank");
        }
        return stripped;
    }

    /** The later date, if present, is not before the earlier one. */
    static void notBefore(Optional<YearMonth> later, YearMonth earlier, String laterName, String earlierName) {
        Objects.requireNonNull(earlier, earlierName);
        Objects.requireNonNull(later, laterName);
        later.ifPresent(date -> {
            if (date.isBefore(earlier)) {
                throw new IllegalArgumentException(
                        "The " + laterName + " " + date + " is before the " + earlierName + " " + earlier);
            }
        });
    }
}
