package jobassistant.app.port;

/** Checks whether Ollama can be used at an address with a model (SRS-3, SRS-57). Never throws. */
public interface OllamaHealth {

    OllamaStatus check(OllamaEndpoint endpoint);
}
