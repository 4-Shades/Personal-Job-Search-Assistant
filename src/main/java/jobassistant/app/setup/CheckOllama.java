package jobassistant.app.setup;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.OllamaHealth;
import jobassistant.app.port.OllamaStatus;

/** SRS-3: checks Ollama and turns the result into guidance for the user instead of an error (V14). */
public final class CheckOllama {

    private final OllamaHealth health;

    public CheckOllama(OllamaHealth health) {
        this.health = Objects.requireNonNull(health, "health");
    }

    public OllamaGuidance check(OllamaEndpoint endpoint) {
        Objects.requireNonNull(endpoint, "endpoint");
        String pull = "ollama pull " + endpoint.model();
        return switch (health.check(endpoint)) {
            case OllamaStatus.Ready ready -> new OllamaGuidance(true,
                    "Ollama is running at " + endpoint.address() + " with " + endpoint.model() + ".", List.of());
            case OllamaStatus.Unreachable unreachable -> new OllamaGuidance(false,
                    "Ollama cannot be reached at " + endpoint.address() + ".",
                    List.of(
                            "If Ollama is not installed, download it from https://ollama.com/download and install it.",
                            "Start Ollama: on Windows and macOS, open the Ollama app; on Linux, run: ollama serve",
                            "Then install the model: " + pull,
                            "If Ollama runs at another address, change the address in the Ollama settings."));
            case OllamaStatus.ModelMissing missing -> {
                List<String> steps = new ArrayList<>();
                steps.add("Run this command: " + pull);
                if (!missing.installedModels().isEmpty()) {
                    steps.add("Or choose an installed model in the Ollama settings: "
                            + String.join(", ", missing.installedModels()));
                }
                yield new OllamaGuidance(false,
                        "Ollama is running, but the model " + endpoint.model() + " is not installed.", steps);
            }
        };
    }
}
