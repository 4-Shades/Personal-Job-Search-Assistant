package jobassistant.infra.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The passphrase is stretched before H2 sees it, because H2 itself uses only 10 iterations. */
@Tag("unit")
@Tag("SRS-58")
@Tag("SRS-79")
@DisplayName("Passphrase keys")
class PassphraseKeysTest {

    private static final int ITERATIONS = 1_000;
    private static final byte[] SALT = "0123456789abcdef".getBytes();
    private static final byte[] OTHER_SALT = "fedcba9876543210".getBytes();

    private static PassphraseKeys derive(String passphrase, byte[] salt) {
        return PassphraseKeys.derive(passphrase.toCharArray(), salt, ITERATIONS);
    }

    @Test
    @DisplayName("the same passphrase and salt give the same keys")
    void deterministic() {
        PassphraseKeys first = derive("correct horse", SALT);
        PassphraseKeys second = derive("correct horse", SALT);

        assertThat(first.filePassword()).isEqualTo(second.filePassword());
        assertThat(first.userPassword()).isEqualTo(second.userPassword());
        assertThat(first.verifier()).isEqualTo(second.verifier());
    }

    @Test
    @DisplayName("a different salt gives different keys")
    void saltMatters() {
        assertThat(derive("correct horse", SALT).filePassword())
                .isNotEqualTo(derive("correct horse", OTHER_SALT).filePassword());
    }

    @Test
    @DisplayName("a wrong passphrase does not match the stored verifier")
    void wrongPassphraseDoesNotVerify() {
        byte[] stored = derive("correct horse", SALT).verifier();

        assertThat(derive("correct horse", SALT).matches(stored)).isTrue();
        assertThat(derive("wrong horse", SALT).matches(stored)).isFalse();
    }

    @Test
    @DisplayName("the file key, user key and verifier are independent of each other")
    void keysAreSeparate() {
        PassphraseKeys keys = derive("correct horse", SALT);

        assertThat(keys.filePassword()).isNotEqualTo(keys.userPassword());
        assertThat(new String(keys.filePassword())).doesNotContain(new String(keys.userPassword()));
        assertThat(keys.verifier()).hasSize(32);
    }

    @Test
    @DisplayName("passwords are 64 hex digits, since H2 separates its two passwords with a space")
    void passwordsAreHex() {
        PassphraseKeys keys = derive("correct horse", SALT);

        assertThat(new String(keys.filePassword())).matches("[0-9a-f]{64}");
        assertThat(new String(keys.userPassword())).matches("[0-9a-f]{64}");
    }

    @Test
    @DisplayName("the passphrase does not appear in any derived value")
    void passphraseNotInKeys() {
        PassphraseKeys keys = derive("correct horse", SALT);

        assertThat(new String(keys.filePassword())).doesNotContain("correct");
        assertThat(Arrays.toString(keys.verifier())).doesNotContain("correct");
    }

    @Test
    @DisplayName("an empty passphrase and a short salt are refused")
    void refusesWeakInput() {
        assertThatThrownBy(() -> derive("", SALT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The passphrase must not be empty");
        assertThatThrownBy(() -> derive("correct horse", new byte[8]))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The salt must be at least 16 bytes");
    }
}
