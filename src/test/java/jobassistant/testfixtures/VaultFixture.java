package jobassistant.testfixtures;

import java.nio.file.Path;
import jobassistant.infra.vault.H2Vault;
import jobassistant.infra.vault.VaultSettings;

/** A real encrypted vault in a temporary folder, with fast key stretching for tests. */
public final class VaultFixture {

    public static final String PASSPHRASE = "correct horse";

    private VaultFixture() {
    }

    public static VaultSettings settings() {
        return VaultSettings.defaults().withKdfIterations(1_000);
    }

    public static H2Vault create(Path folder) {
        return H2Vault.create(folder, PASSPHRASE.toCharArray(), settings());
    }

    public static H2Vault open(Path folder) {
        return H2Vault.open(folder, PASSPHRASE.toCharArray(), settings());
    }
}
