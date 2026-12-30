package jobassistant.app.setup;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import jobassistant.app.port.AppConfigStore;
import jobassistant.app.port.PassphraseRejectedException;
import jobassistant.app.port.UpgradeFailedException;
import jobassistant.app.port.VaultInUseException;
import jobassistant.app.port.Vaults;

/** SRS-58: at start, decide between setup and unlock, and unlock with the passphrase. */
public final class Unlock {

    private final Vaults vaults;
    private final AppConfigStore config;

    public Unlock(Vaults vaults, AppConfigStore config) {
        this.vaults = Objects.requireNonNull(vaults, "vaults");
        this.config = Objects.requireNonNull(config, "config");
    }

    public StartState start() {
        Optional<Path> folder = config.dataFolder();
        if (folder.isEmpty()) {
            return new StartState.NeedsSetup(null);
        }
        if (!vaults.exists(folder.get())) {
            return new StartState.NeedsSetup("No vault was found in " + folder.get()
                    + ". Set up a new vault, or choose the folder that holds yours.");
        }
        return new StartState.NeedsUnlock(folder.get());
    }

    public UnlockResult unlock(char[] passphrase) {
        Objects.requireNonNull(passphrase, "passphrase");
        Optional<Path> folder = config.dataFolder().filter(vaults::exists);
        if (folder.isEmpty()) {
            return new UnlockResult.NeedsSetup();
        }
        if (passphrase.length == 0) {
            return new UnlockResult.WrongPassphrase();
        }
        try {
            return new UnlockResult.Unlocked(vaults.open(folder.get(), passphrase));
        } catch (VaultInUseException e) {
            return new UnlockResult.InUse();
        } catch (PassphraseRejectedException e) {
            return new UnlockResult.WrongPassphrase();
        } catch (UpgradeFailedException e) {
            return new UnlockResult.UpgradeFailed(e.getMessage(), e.backup());
        }
    }
}
