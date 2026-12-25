package jobassistant.infra.vault;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Keys derived from the unlock passphrase.
 *
 * <p>H2 turns its file password into the AES key with only 10 PBKDF2 iterations, so the
 * passphrase never goes to H2 directly. It is stretched here with PBKDF2-HMAC-SHA256 into a
 * 256-bit master key, and HMAC-SHA256 with fixed labels expands that into three independent
 * values: the H2 file password, the H2 user password, and a verifier stored in the header.
 * Checking the verifier first means a wrong passphrase never opens the database file.
 */
final class PassphraseKeys {

    static final String KDF = "PBKDF2WithHmacSHA256";
    static final int MIN_SALT_BYTES = 16;

    private static final String HMAC = "HmacSHA256";
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private final char[] filePassword;
    private final char[] userPassword;
    private final byte[] verifier;

    private PassphraseKeys(char[] filePassword, char[] userPassword, byte[] verifier) {
        this.filePassword = filePassword;
        this.userPassword = userPassword;
        this.verifier = verifier;
    }

    /** The passphrase array is not changed or kept. */
    static PassphraseKeys derive(char[] passphrase, byte[] salt, int iterations) {
        Objects.requireNonNull(passphrase, "passphrase");
        Objects.requireNonNull(salt, "salt");
        if (passphrase.length == 0) {
            throw new IllegalArgumentException("The passphrase must not be empty");
        }
        if (salt.length < MIN_SALT_BYTES) {
            throw new IllegalArgumentException("The salt must be at least " + MIN_SALT_BYTES + " bytes");
        }
        if (iterations < 1) {
            throw new IllegalArgumentException("The iteration count must be at least 1");
        }
        byte[] master = stretch(passphrase, salt, iterations);
        byte[] file = null;
        byte[] user = null;
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(master, HMAC));
            file = mac.doFinal(label("h2-file"));
            user = mac.doFinal(label("h2-user"));
            byte[] check = mac.doFinal(label("verifier"));
            return new PassphraseKeys(hex(file), hex(user), check);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        } finally {
            Arrays.fill(master, (byte) 0);
            if (file != null) {
                Arrays.fill(file, (byte) 0);
            }
            if (user != null) {
                Arrays.fill(user, (byte) 0);
            }
        }
    }

    private static byte[] stretch(char[] passphrase, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(passphrase, salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance(KDF).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(KDF + " is not available", e);
        } finally {
            spec.clearPassword();
        }
    }

    char[] filePassword() {
        return filePassword.clone();
    }

    char[] userPassword() {
        return userPassword.clone();
    }

    byte[] verifier() {
        return verifier.clone();
    }

    /** Constant-time comparison with the verifier stored in the header. */
    boolean matches(byte[] storedVerifier) {
        return MessageDigest.isEqual(verifier, storedVerifier);
    }

    /** H2's password for an encrypted database: the file password, a space, the user password. */
    char[] h2Password() {
        char[] combined = new char[filePassword.length + 1 + userPassword.length];
        System.arraycopy(filePassword, 0, combined, 0, filePassword.length);
        combined[filePassword.length] = ' ';
        System.arraycopy(userPassword, 0, combined, filePassword.length + 1, userPassword.length);
        return combined;
    }

    /** Overwrites the derived values once they are no longer needed. */
    void destroy() {
        Arrays.fill(filePassword, '\0');
        Arrays.fill(userPassword, '\0');
        Arrays.fill(verifier, (byte) 0);
    }

    private static byte[] label(String name) {
        return ("jobassistant-vault/" + name).getBytes(StandardCharsets.US_ASCII);
    }

    /** Hex digits straight into a char array, so no String holds the key. */
    private static char[] hex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            out[2 * i] = HEX[(bytes[i] >> 4) & 0xF];
            out[2 * i + 1] = HEX[bytes[i] & 0xF];
        }
        return out;
    }
}
