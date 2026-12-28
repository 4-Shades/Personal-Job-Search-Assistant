package jobassistant.app.setup;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The unlock passphrase: at least 12 characters, entered twice (decision 0005). */
@Tag("unit")
@Tag("SRS-57")
@DisplayName("Passphrase policy")
class PassphrasePolicyTest {

    private static String problem(String passphrase, String confirmation) {
        return PassphrasePolicy.problem(passphrase.toCharArray(), confirmation.toCharArray()).orElse(null);
    }

    @Test
    @DisplayName("12 or more characters, typed the same twice, is accepted")
    void accepts() {
        assertThat(problem("correct horse", "correct horse")).isNull();
        assertThat(problem("twelve chars", "twelve chars")).isNull();
    }

    @Test
    @DisplayName("fewer than 12 characters is refused")
    void tooShort() {
        assertThat(problem("eleven char", "eleven char")).isEqualTo("The passphrase must have at least 12 characters");
    }

    @Test
    @DisplayName("characters are counted as the user sees them, so accented letters count once")
    void countsCodePoints() {
        assertThat(problem("ñandú ñandú!", "ñandú ñandú!")).isNull();
        assertThat(problem("😀😀😀😀😀😀😀😀😀😀😀", "😀😀😀😀😀😀😀😀😀😀😀"))
                .isEqualTo("The passphrase must have at least 12 characters");
    }

    @Test
    @DisplayName("two different entries are refused")
    void mismatch() {
        assertThat(problem("correct horse", "correct horse!")).isEqualTo("The two passphrases are not the same");
    }
}
