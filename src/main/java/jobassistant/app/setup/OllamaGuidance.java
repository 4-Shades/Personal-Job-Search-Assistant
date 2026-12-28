package jobassistant.app.setup;

import java.util.List;
import java.util.Objects;

/** What to tell the user about Ollama: a one-line summary and, if it is not ready, the steps (SRS-3). */
public record OllamaGuidance(boolean ready, String summary, List<String> steps) {

    public OllamaGuidance {
        Objects.requireNonNull(summary, "summary");
        steps = List.copyOf(steps);
    }
}
