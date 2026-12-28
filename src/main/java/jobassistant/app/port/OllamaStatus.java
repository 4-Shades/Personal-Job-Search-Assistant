package jobassistant.app.port;

import java.util.List;
import java.util.Objects;

/** What the Ollama health check found (SRS-3). */
public sealed interface OllamaStatus {

    /** Ollama answers at the address and lists the model. */
    record Ready() implements OllamaStatus {
    }

    /** Nothing usable answers at the address. */
    record Unreachable(String reason) implements OllamaStatus {

        public Unreachable {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** Ollama answers, but the model is not installed. */
    record ModelMissing(List<String> installedModels) implements OllamaStatus {

        public ModelMissing {
            installedModels = List.copyOf(installedModels);
        }
    }
}
