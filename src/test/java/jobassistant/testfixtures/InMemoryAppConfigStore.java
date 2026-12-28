package jobassistant.testfixtures;

import java.nio.file.Path;
import java.util.Optional;
import jobassistant.app.port.AppConfigStore;

/** Remembers the data folder in memory. */
public final class InMemoryAppConfigStore implements AppConfigStore {

    private volatile Path dataFolder;

    @Override
    public Optional<Path> dataFolder() {
        return Optional.ofNullable(dataFolder);
    }

    @Override
    public void saveDataFolder(Path folder) {
        dataFolder = folder;
    }
}
