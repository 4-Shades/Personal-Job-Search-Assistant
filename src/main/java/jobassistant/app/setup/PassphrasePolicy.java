package jobassistant.app.setup;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/**
 * The unlock passphrase: at least {@value #MIN_LENGTH} characters, typed the same twice, with no
 * rules about character classes (decision 0005, following NIST SP 800-63B).
 */
public final class PassphrasePolicy {

    public static final int MIN_LENGTH = 12;

    private PassphrasePolicy() {
    }

    /** The problem to show the user, or empty if the passphrase is acceptable. */
    public static Optional<String> problem(char[] passphrase, char[] confirmation) {
        Objects.requireNonNull(passphrase, "passphrase");
        Objects.requireNonNull(confirmation, "confirmation");
        if (Character.codePointCount(passphrase, 0, passphrase.length) < MIN_LENGTH) {
            return Optional.of("The passphrase must have at least " + MIN_LENGTH + " characters");
        }
        if (!Arrays.equals(passphrase, confirmation)) {
            return Optional.of("The two passphrases are not the same");
        }
        return Optional.empty();
    }
}
