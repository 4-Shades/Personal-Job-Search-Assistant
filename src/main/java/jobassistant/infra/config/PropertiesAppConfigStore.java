package jobassistant.infra.config;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import jobassistant.app.port.AppConfigStore;

/**
 * Remembers the data folder in {@value #FILE} in the user's configuration folder. That is the
 * only thing kept outside the vault, because it is needed to find the vault.
 */
public final class PropertiesAppConfigStore implements AppConfigStore {

    public static final String FILE = "app.properties";
    public static final String CONFIG_DIR_PROPERTY = "jobassistant.configDir";

    private static final String DATA_FOLDER = "dataFolder";

    private final Path folder;

    public PropertiesAppConfigStore(Path folder) {
        this.folder = Objects.requireNonNull(folder, "folder");
    }

    public static PropertiesAppConfigStore forCurrentUser() {
        return new PropertiesAppConfigStore(defaultFolder());
    }

    /**
     * {@code -Djobassistant.configDir} if set. Otherwise {@code %APPDATA%} on Windows,
     * {@code ~/Library/Application Support} on macOS, and {@code $XDG_CONFIG_HOME} or
     * {@code ~/.config} elsewhere.
     */
    public static Path defaultFolder() {
        String override = System.getProperty(CONFIG_DIR_PROPERTY);
        if (override != null && !override.isBlank()) {
            return Path.of(override);
        }
        Path home = Path.of(System.getProperty("user.home"));
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            Path base = appData == null ? home.resolve("AppData").resolve("Roaming") : Path.of(appData);
            return base.resolve("PersonalJobSearchAssistant");
        }
        if (os.contains("mac")) {
            return home.resolve("Library").resolve("Application Support").resolve("PersonalJobSearchAssistant");
        }
        String xdg = System.getenv("XDG_CONFIG_HOME");
        Path base = xdg == null || xdg.isBlank() ? home.resolve(".config") : Path.of(xdg);
        return base.resolve("personal-job-search-assistant");
    }

    @Override
    public Optional<Path> dataFolder() {
        Path file = folder.resolve(FILE);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("The settings file " + file + " cannot be read", e);
        }
        String value = properties.getProperty(DATA_FOLDER);
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(Path.of(value));
    }

    @Override
    public void saveDataFolder(Path dataFolder) {
        Objects.requireNonNull(dataFolder, "dataFolder");
        Properties properties = new Properties();
        properties.setProperty(DATA_FOLDER, dataFolder.toAbsolutePath().toString());
        Path file = folder.resolve(FILE);
        Path temporary = folder.resolve(FILE + ".tmp");
        try {
            Files.createDirectories(folder);
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, "Personal Job Search Assistant: where the vault is. Holds no secret.");
            }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("The settings file " + file + " cannot be written", e);
        }
    }
}
