package jobassistant.app.setup;

import java.nio.file.Path;
import java.util.Objects;
import jobassistant.app.port.OllamaEndpoint;

/**
 * What the setup wizard collected (SRS-57, SRS-59).
 *
 * @param dataFolder            the folder chosen for the vault, or null if none was chosen
 * @param understandsNoRecovery the user ticked that a lost passphrase cannot be recovered
 */
public record SetupRequest(Path dataFolder, char[] passphrase, char[] confirmation, boolean understandsNoRecovery,
        OllamaEndpoint endpoint) {

    public SetupRequest {
        Objects.requireNonNull(passphrase, "passphrase");
        Objects.requireNonNull(confirmation, "confirmation");
        Objects.requireNonNull(endpoint, "endpoint");
    }
}
