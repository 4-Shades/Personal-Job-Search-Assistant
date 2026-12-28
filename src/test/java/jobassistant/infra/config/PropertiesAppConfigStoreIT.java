package jobassistant.infra.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Where the data folder is remembered between runs (SRS-57). */
@Tag("integration")
@Tag("SRS-57")
@DisplayName("App config store")
class PropertiesAppConfigStoreIT {

    @TempDir
    Path configFolder;

    @Test
    @DisplayName("on first run no data folder is remembered")
    void emptyAtFirst() {
        assertThat(new PropertiesAppConfigStore(configFolder).dataFolder()).isEmpty();
    }

    @Test
    @DisplayName("the chosen data folder is remembered across restarts")
    void remembers(@TempDir Path dataFolder) {
        new PropertiesAppConfigStore(configFolder).saveDataFolder(dataFolder);

        assertThat(new PropertiesAppConfigStore(configFolder).dataFolder()).hasValue(dataFolder.toAbsolutePath());
    }

    @Test
    @DisplayName("the config file holds only the data folder")
    void holdsOnlyTheFolder(@TempDir Path dataFolder) throws Exception {
        new PropertiesAppConfigStore(configFolder).saveDataFolder(dataFolder);

        String text = Files.readString(configFolder.resolve(PropertiesAppConfigStore.FILE));
        assertThat(text.lines().filter(line -> !line.startsWith("#")).toList())
                .singleElement().asString().startsWith("dataFolder=");
    }

    @Test
    @DisplayName("the default location can be overridden with -Djobassistant.configDir")
    void overridable() {
        String previous = System.setProperty(PropertiesAppConfigStore.CONFIG_DIR_PROPERTY, configFolder.toString());
        try {
            assertThat(PropertiesAppConfigStore.defaultFolder()).isEqualTo(configFolder);
        } finally {
            if (previous == null) {
                System.clearProperty(PropertiesAppConfigStore.CONFIG_DIR_PROPERTY);
            } else {
                System.setProperty(PropertiesAppConfigStore.CONFIG_DIR_PROPERTY, previous);
            }
        }
    }
}
