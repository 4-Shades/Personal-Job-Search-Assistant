package jobassistant.app.port;

import java.nio.file.Path;

/** Creates and opens vaults (SRS-57, SRS-58). Passphrase arrays are not changed or kept. */
public interface Vaults {

    boolean exists(Path folder);

    VaultSession create(Path folder, char[] passphrase);

    /**
     * @throws VaultInUseException         if it is open already, here or in another process (SRS-63)
     * @throws PassphraseRejectedException if the passphrase is wrong
     * @throws UpgradeFailedException      if a schema upgrade failed and the vault was put back
     */
    VaultSession open(Path folder, char[] passphrase);
}
