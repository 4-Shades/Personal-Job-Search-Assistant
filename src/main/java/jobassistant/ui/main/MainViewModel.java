package jobassistant.ui.main;

import java.util.Objects;
import java.util.concurrent.Executor;
import jobassistant.app.knowledge.ManageEvidence;
import jobassistant.app.knowledge.ManageProfile;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.app.setup.ManageOllamaSettings;
import jobassistant.ui.knowledge.EvidenceViewModel;
import jobassistant.ui.profile.ProfileViewModel;
import jobassistant.ui.setup.OllamaCheckViewModel;

/**
 * The main window after unlock (SRS-1): the Ollama status banner (SRS-3), the knowledge base
 * and profile views, and settings (SRS-2). Job list, match details and document review follow.
 */
public final class MainViewModel {

    private final VaultSession session;
    private final OllamaCheckViewModel ollama;
    private final EvidenceViewModel evidence;
    private final ProfileViewModel profile;

    public MainViewModel(VaultSession session, CheckOllama checkOllama, Executor background, Executor fx) {
        this.session = Objects.requireNonNull(session, "session");
        ManageOllamaSettings settings = new ManageOllamaSettings(session, checkOllama);
        // Checking stores what was typed first, so the banner and later LLM requests use the same endpoint.
        this.ollama = new OllamaCheckViewModel(settings::save, background, fx, settings.current());
        this.evidence = new EvidenceViewModel(new ManageEvidence(session.transactions(), session.evidence()));
        this.profile = new ProfileViewModel(
                new ManageProfile(session.transactions(), session.profile(), session.targets()));
    }

    /** Loads the views and checks Ollama at the stored address and model. */
    public void start() {
        evidence.load();
        profile.load();
        ollama.check();
    }

    public OllamaCheckViewModel ollama() {
        return ollama;
    }

    public EvidenceViewModel evidence() {
        return evidence;
    }

    public ProfileViewModel profile() {
        return profile;
    }

    public String folderText() {
        return "Vault: " + session.dataFolder();
    }

    /** Locks the vault. */
    public void close() {
        session.close();
    }
}
