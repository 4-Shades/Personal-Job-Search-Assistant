package jobassistant.infra.vault;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.Properties;

/**
 * The plain-text file next to the database: how to derive the keys from the passphrase. It
 * holds no secret. The verifier lets a wrong passphrase be refused before H2 opens the file.
 */
record VaultHeader(int iterations, byte[] salt, byte[] verifier) {

    static final int FORMAT = 1;

    static VaultHeader read(Path file) {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.US_ASCII)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new VaultException("The vault header " + file + " cannot be read", e);
        }
        try {
            if (Integer.parseInt(properties.getProperty("format", "")) != FORMAT) {
                throw new VaultException("The vault header " + file + " has an unknown format");
            }
            if (!PassphraseKeys.KDF.equals(properties.getProperty("kdf"))) {
                throw new VaultException("The vault header " + file + " names an unknown key derivation");
            }
            Base64.Decoder base64 = Base64.getDecoder();
            return new VaultHeader(
                    Integer.parseInt(properties.getProperty("iterations", "")),
                    base64.decode(properties.getProperty("salt", "")),
                    base64.decode(properties.getProperty("verifier", "")));
        } catch (IllegalArgumentException e) {
            throw new VaultException("The vault header " + file + " is damaged", e);
        }
    }

    /** Written to a temporary file and moved into place, so a crash leaves the old header or the new one. */
    void write(Path file) {
        Base64.Encoder base64 = Base64.getEncoder();
        String text = """
                # Personal Job Search Assistant vault header. Not secret: no passphrase or key.
                format=%d
                kdf=%s
                iterations=%d
                salt=%s
                verifier=%s
                """.formatted(FORMAT, PassphraseKeys.KDF, iterations,
                base64.encodeToString(salt), base64.encodeToString(verifier));
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.writeString(temporary, text, StandardCharsets.US_ASCII);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new VaultException("The vault header " + file + " cannot be written", e);
        }
    }
}
