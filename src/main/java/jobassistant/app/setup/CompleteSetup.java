package jobassistant.app.setup;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import jobassistant.app.port.AppConfigStore;
import jobassistant.app.port.VaultSession;
import jobassistant.app.port.Vaults;

/**
 * First-run setup (SRS-57): create the vault in the chosen folder with the passphrase, store the
 * Ollama settings in it and remember the folder. Ollama does not have to be running (V14).
 */
public final class CompleteSetup {

    private final Vaults vaults;
    private final AppConfigStore config;

    public CompleteSetup(Vaults vaults, AppConfigStore config) {
        this.vaults = Objects.requireNonNull(vaults, "vaults");
        this.config = Objects.requireNonNull(config, "config");
    }

    public SetupResult complete(SetupRequest request) {
        Objects.requireNonNull(request, "request");
        Path folder = request.dataFolder();
        if (folder == null) {
            return new SetupResult.Refused("Choose a data folder");
        }
        if (vaults.exists(folder)) {
            return new SetupResult.Refused("This folder already holds a vault");
        }
        Optional<String> problem = PassphrasePolicy.problem(request.passphrase(), request.confirmation());
        if (problem.isPresent()) {
            return new SetupResult.Refused(problem.get());
        }
        if (!request.understandsNoRecovery()) {
            return new SetupResult.Refused("Confirm that you understand a lost passphrase cannot be recovered");
        }

        VaultSession session = vaults.create(folder, request.passphrase());
        try {
            session.transactions().run(() -> session.settings().saveOllamaEndpoint(request.endpoint()));
            config.saveDataFolder(folder);
            return new SetupResult.Completed(session);
        } catch (RuntimeException e) {
            session.close();
            throw e;
        }
    }

    /** True if the folder already holds a vault, so setup there would be refused. */
    public boolean holdsVault(Path folder) {
        return vaults.exists(Objects.requireNonNull(folder, "folder"));
    }

    /** Uses a vault that is already in the folder, for example after a reinstall. False if there is none. */
    public boolean useExisting(Path folder) {
        Objects.requireNonNull(folder, "folder");
        if (!vaults.exists(folder)) {
            return false;
        }
        config.saveDataFolder(folder);
        return true;
    }
}
