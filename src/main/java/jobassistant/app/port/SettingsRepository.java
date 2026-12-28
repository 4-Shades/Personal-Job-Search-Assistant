package jobassistant.app.port;

/** Settings kept in the vault. Use inside {@link Transactions}. */
public interface SettingsRepository {

    /** The stored Ollama address and model, or the defaults if none were saved. */
    OllamaEndpoint ollamaEndpoint();

    void saveOllamaEndpoint(OllamaEndpoint endpoint);
}
