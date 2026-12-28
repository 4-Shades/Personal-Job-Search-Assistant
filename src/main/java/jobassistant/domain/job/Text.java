package jobassistant.domain.job;

import java.util.Objects;
import java.util.Optional;

/** Text checks shared by the job types. */
final class Text {

    private Text() {
    }

    /** Trimmed, not blank, and not longer than the limit. */
    static String required(String value, String what, int maxLength) {
        Objects.requireNonNull(value, what);
        String stripped = value.strip();
        if (stripped.isEmpty()) {
            throw new IllegalArgumentException("The " + what + " must not be blank");
        }
        if (stripped.length() > maxLength) {
            throw new IllegalArgumentException("The " + what + " must not be longer than " + maxLength + " characters");
        }
        return stripped;
    }

    /** Trimmed; blank counts as not stated. */
    static Optional<String> optional(Optional<String> value, String what, int maxLength) {
        Objects.requireNonNull(value, what);
        return value.map(String::strip).filter(text -> !text.isEmpty())
                .map(text -> required(text, what, maxLength));
    }
}
