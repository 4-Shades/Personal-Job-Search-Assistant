package jobassistant.ui;

import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import javafx.application.Platform;
import jobassistant.app.port.AppConfigStore;
import jobassistant.app.port.DocumentReader;
import jobassistant.app.port.OllamaHealth;
import jobassistant.app.port.Vaults;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.document.DocumentFileReader;
import jobassistant.infra.llm.OllamaHealthCheck;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.infra.vault.VaultSettings;

/**
 * The composition root: which adapters the interface uses. Tests pass their own.
 *
 * @param background runs slow work, such as unlocking or checking Ollama, off the JavaFX thread (SRS-71)
 * @param fx         runs results back on the JavaFX thread
 * @param importPicker asks which file to import
 */
public record Wiring(AppConfigStore config, Vaults vaults, OllamaHealth health, Executor background, Executor fx,
        Path suggestedDataFolder, DocumentReader documentReader, FilePicker importPicker) {

    public Wiring {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(vaults, "vaults");
        Objects.requireNonNull(health, "health");
        Objects.requireNonNull(background, "background");
        Objects.requireNonNull(fx, "fx");
        Objects.requireNonNull(suggestedDataFolder, "suggestedDataFolder");
        Objects.requireNonNull(documentReader, "documentReader");
        Objects.requireNonNull(importPicker, "importPicker");
    }

    public Wiring withImportPicker(FilePicker picker) {
        return new Wiring(config, vaults, health, background, fx, suggestedDataFolder, documentReader, picker);
    }

    public static Wiring production() {
        Executor background = Executors.newSingleThreadExecutor(work -> {
            Thread thread = new Thread(work, "background-work");
            thread.setDaemon(true);
            return thread;
        });
        return new Wiring(
                PropertiesAppConfigStore.forCurrentUser(),
                new H2Vaults(VaultSettings.defaults()),
                new OllamaHealthCheck(),
                background,
                Platform::runLater,
                Path.of(System.getProperty("user.home"), "PersonalJobSearchAssistant"),
                new DocumentFileReader(),
                FilePicker.importDialog());
    }
}
