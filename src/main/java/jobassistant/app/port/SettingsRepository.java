package jobassistant.app.port;

import jobassistant.domain.match.Weights;

/** Settings kept in the vault. Use inside {@link Transactions}. */
public interface SettingsRepository {

    /** The stored Ollama address and model, or the defaults if none were saved. */
    OllamaEndpoint ollamaEndpoint();

    void saveOllamaEndpoint(OllamaEndpoint endpoint);

    /** The stored factor weights, or the defaults if none were saved (SRS-29). */
    Weights weights();

    void saveWeights(Weights weights);
}
