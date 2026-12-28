package jobassistant.ui.main;

import java.util.Objects;
import java.util.concurrent.Executor;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.app.setup.ManageOllamaSettings;
import jobassistant.ui.setup.OllamaCheckViewModel;

/**
 * The main window after unlock: the Ollama status banner (SRS-3) and the Ollama settings
 * (SRS-2). The other views (SRS-1) arrive from phase 9.
 */
public final class MainViewModel {

    private final VaultSession session;
    private final OllamaCheckViewModel ollama;

    public MainViewModel(VaultSession session, CheckOllama checkOllama, Executor background, Executor fx) {
        this.session = Objects.requireNonNull(session, "session");
        ManageOllamaSettings settings = new ManageOllamaSettings(session, checkOllama);
        // Checking stores what was typed first, so the banner and later LLM requests use the same endpoint.
        this.ollama = new OllamaCheckViewModel(settings::save, background, fx, settings.current());
    }

    /** Checks Ollama at the stored address and model. */
    public void start() {
        ollama.check();
    }

    public OllamaCheckViewModel ollama() {
        return ollama;
    }

    public String folderText() {
        return "Vault: " + session.dataFolder();
    }

    /** Locks the vault. */
    public void close() {
        session.close();
    }
}
