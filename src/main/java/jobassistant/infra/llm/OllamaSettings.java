package jobassistant.infra.llm;

import java.time.Duration;
import java.util.Objects;

/**
 * Connection settings for the local Ollama server (SRS-2).
 *
 * <p>From phase 8 these come from the settings screen and the vault. Until then,
 * {@link #fromSystemProperties()} lets tests and spikes choose a server and model
 * with {@code -Dollama.baseUrl}, {@code -Dollama.model} and
 * {@code -Dollama.timeoutSeconds}.
 */
public record OllamaSettings(
        String baseUrl,
        String modelName,
        Duration timeout,
        double temperature,
        int seed,
        int contextWindow) {

    public static final String DEFAULT_BASE_URL = "http://localhost:11434";
    public static final String DEFAULT_MODEL = "llama3.2:3b";

    public OllamaSettings {
        Objects.requireNonNull(baseUrl, "baseUrl");
        Objects.requireNonNull(modelName, "modelName");
        Objects.requireNonNull(timeout, "timeout");
    }

    /**
     * Defaults for extraction: temperature 0 and a fixed seed, so repeated runs
     * on the same model give comparable results (TDD.md section 8).
     */
    public static OllamaSettings defaults() {
        return new OllamaSettings(DEFAULT_BASE_URL, DEFAULT_MODEL, Duration.ofSeconds(180), 0.0, 42, 8192);
    }

    public static OllamaSettings fromSystemProperties() {
        OllamaSettings d = defaults();
        String timeoutSeconds = System.getProperty("ollama.timeoutSeconds");
        return new OllamaSettings(
                System.getProperty("ollama.baseUrl", d.baseUrl()),
                System.getProperty("ollama.model", d.modelName()),
                timeoutSeconds == null ? d.timeout() : Duration.ofSeconds(Long.parseLong(timeoutSeconds)),
                d.temperature(),
                d.seed(),
                d.contextWindow());
    }
}
