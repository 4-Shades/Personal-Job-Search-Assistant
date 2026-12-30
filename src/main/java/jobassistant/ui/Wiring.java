package jobassistant.ui;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import javafx.application.Platform;
import jobassistant.app.port.AppConfigStore;
import jobassistant.app.port.DocumentReader;
import jobassistant.app.port.GitHubClient;
import jobassistant.app.port.OllamaHealth;
import jobassistant.app.port.Vaults;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.document.DocumentFileReader;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.infra.http.JdkHttpGateway;
import jobassistant.infra.llm.OllamaHealthCheck;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.infra.vault.VaultSettings;
import jobassistant.wiring.AnalysisAdapters;
import jobassistant.wiring.DiscoveryAdapters;
import jobassistant.wiring.MatchingAdapters;

/**
 * The composition root: which adapters the interface uses. Tests pass their own.
 *
 * @param background runs slow work, such as unlocking or checking Ollama, off the JavaFX thread (SRS-71)
 * @param fx         runs results back on the JavaFX thread
 * @param importPicker asks which file to import
 * @param savePicker   asks where to save an exported document
 * @param github       GitHub's API, for the repositories the user selects
 * @param clock        the time and the user's time zone, for the date a job is found
 * @param discovery    the gateway, readers and waiting that job discovery uses
 * @param analysis     the model and the thread that job analysis and drafting use
 * @param matching     the embedding model and the thread that evidence matching uses
 * @param automation   the timer and the thread that workflow runs use
 * @param desktop      the tray, starting at login, email, and how to end the application
 */
public record Wiring(AppConfigStore config, Vaults vaults, OllamaHealth health, Executor background, Executor fx,
        Path suggestedDataFolder, DocumentReader documentReader, FilePicker importPicker, SavePicker savePicker,
        GitHubClient github, Clock clock, DiscoveryAdapters discovery, AnalysisAdapters analysis,
        MatchingAdapters matching, AutomationAdapters automation, DesktopAdapters desktop) {

    public Wiring {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(vaults, "vaults");
        Objects.requireNonNull(health, "health");
        Objects.requireNonNull(background, "background");
        Objects.requireNonNull(fx, "fx");
        Objects.requireNonNull(suggestedDataFolder, "suggestedDataFolder");
        Objects.requireNonNull(documentReader, "documentReader");
        Objects.requireNonNull(importPicker, "importPicker");
        Objects.requireNonNull(savePicker, "savePicker");
        Objects.requireNonNull(github, "github");
        Objects.requireNonNull(clock, "clock");
        Objects.requireNonNull(discovery, "discovery");
        Objects.requireNonNull(analysis, "analysis");
        Objects.requireNonNull(matching, "matching");
        Objects.requireNonNull(automation, "automation");
        Objects.requireNonNull(desktop, "desktop");
    }

    public Wiring withImportPicker(FilePicker picker) {
        return new Wiring(config, vaults, health, background, fx, suggestedDataFolder, documentReader, picker,
                savePicker, github, clock, discovery, analysis, matching, automation, desktop);
    }

    public Wiring withSavePicker(SavePicker picker) {
        return new Wiring(config, vaults, health, background, fx, suggestedDataFolder, documentReader, importPicker,
                picker, github, clock, discovery, analysis, matching, automation, desktop);
    }

    public Wiring withGitHub(GitHubClient client) {
        return new Wiring(config, vaults, health, background, fx, suggestedDataFolder, documentReader, importPicker,
                savePicker, client, clock, discovery, analysis, matching, automation, desktop);
    }

    public Wiring withClock(Clock newClock) {
        return new Wiring(config, vaults, health, background, fx, suggestedDataFolder, documentReader, importPicker,
                savePicker, github, newClock, discovery, analysis, matching, automation, desktop);
    }

    public Wiring withDiscovery(DiscoveryAdapters adapters) {
        return new Wiring(config, vaults, health, background, fx, suggestedDataFolder, documentReader, importPicker,
                savePicker, github, clock, adapters, analysis, matching, automation, desktop);
    }

    public Wiring withAnalysis(AnalysisAdapters adapters) {
        return new Wiring(config, vaults, health, background, fx, suggestedDataFolder, documentReader, importPicker,
                savePicker, github, clock, discovery, adapters, matching, automation, desktop);
    }

    public Wiring withAutomation(AutomationAdapters adapters) {
        return new Wiring(config, vaults, health, background, fx, suggestedDataFolder, documentReader, importPicker,
                savePicker, github, clock, discovery, analysis, matching, adapters, desktop);
    }

    public Wiring withDesktop(DesktopAdapters adapters) {
        return new Wiring(config, vaults, health, background, fx, suggestedDataFolder, documentReader, importPicker,
                savePicker, github, clock, discovery, analysis, matching, automation, adapters);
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
                FilePicker.importDialog(),
                SavePicker.docxDialog(),
                new GitHubApiClient(new JdkHttpGateway(), Clock.systemUTC()),
                Clock.systemDefaultZone(),
                DiscoveryAdapters.production(),
                AnalysisAdapters.production(),
                MatchingAdapters.production(),
                AutomationAdapters.production(),
                DesktopAdapters.production());
    }
}
