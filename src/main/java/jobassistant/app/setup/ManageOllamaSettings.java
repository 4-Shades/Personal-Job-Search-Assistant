package jobassistant.app.setup;

import java.util.Objects;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.VaultSession;

/** SRS-2: read and change the Ollama address and model in the vault, and check Ollama there. */
public final class ManageOllamaSettings {

    private final VaultSession session;
    private final CheckOllama checkOllama;

    public ManageOllamaSettings(VaultSession session, CheckOllama checkOllama) {
        this.session = Objects.requireNonNull(session, "session");
        this.checkOllama = Objects.requireNonNull(checkOllama, "checkOllama");
    }

    public OllamaEndpoint current() {
        return session.transactions().inTransaction(session.settings()::ollamaEndpoint);
    }

    /** Stores the endpoint, then checks Ollama at it. */
    public OllamaGuidance save(OllamaEndpoint endpoint) {
        Objects.requireNonNull(endpoint, "endpoint");
        session.transactions().run(() -> session.settings().saveOllamaEndpoint(endpoint));
        return checkOllama.check(endpoint);
    }

    /** Checks Ollama at the stored endpoint. */
    public OllamaGuidance check() {
        return checkOllama.check(current());
    }
}
