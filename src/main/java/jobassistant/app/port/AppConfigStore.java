package jobassistant.app.port;

import java.nio.file.Path;
import java.util.Optional;

/**
 * What the application must know before the vault is unlocked: where the data folder is.
 * Nothing else is kept outside the vault.
 */
public interface AppConfigStore {

    /** Empty on first run. */
    Optional<Path> dataFolder();

    void saveDataFolder(Path folder);
}
