package jobassistant.wiring;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import jobassistant.app.port.DraftWriter;
import jobassistant.app.port.RequirementReader;
import jobassistant.infra.llm.OllamaDraftWriter;
import jobassistant.infra.llm.OllamaRequirementReader;
import jobassistant.infra.llm.TechnologyDictionary;

/**
 * What uses the language model: job analysis and document drafting, with an executor of their own. A
 * model call can take minutes on a slow computer, and must not hold up imports or discovery on the
 * shared background thread (SRS-71). One thread for both, so the model gets one request at a time.
 *
 * @param technologies known technology names, which a document may use only if the evidence does
 */
public record AnalysisAdapters(RequirementReader reader, DraftWriter writer, Set<String> technologies,
        Executor executor) {

    public AnalysisAdapters {
        Objects.requireNonNull(reader, "reader");
        Objects.requireNonNull(writer, "writer");
        technologies = Set.copyOf(technologies);
        Objects.requireNonNull(executor, "executor");
    }

    public static AnalysisAdapters production() {
        return new AnalysisAdapters(new OllamaRequirementReader(), new OllamaDraftWriter(),
                TechnologyDictionary.knownNames(), Executors.newSingleThreadExecutor(work -> {
            Thread thread = new Thread(work, "language-model");
            thread.setDaemon(true);
            return thread;
        }));
    }
}
