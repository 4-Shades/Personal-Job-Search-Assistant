package jobassistant.infra.vault;

import java.nio.file.Path;
import java.util.Objects;
import jobassistant.app.port.PassphraseRejectedException;
import jobassistant.app.port.UpgradeFailedException;
import jobassistant.app.port.VaultSession;
import jobassistant.app.port.Vaults;

/** The {@link Vaults} port over {@link H2Vault}, turning vault exceptions into the application's own. */
public final class H2Vaults implements Vaults {

    private final VaultSettings settings;

    public H2Vaults(VaultSettings settings) {
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    @Override
    public boolean exists(Path folder) {
        return H2Vault.exists(folder);
    }

    @Override
    public VaultSession create(Path folder, char[] passphrase) {
        return new H2VaultSession(folder, H2Vault.create(folder, passphrase, settings));
    }

    @Override
    public VaultSession open(Path folder, char[] passphrase) {
        try {
            return new H2VaultSession(folder, H2Vault.open(folder, passphrase, settings));
        } catch (WrongPassphraseException e) {
            throw new PassphraseRejectedException();
        } catch (VaultUpgradeFailedException e) {
            throw new UpgradeFailedException(e.getMessage(), e.backup());
        }
    }
}
