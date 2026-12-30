package jobassistant.app.port;

import jobassistant.domain.match.Weights;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.Workflow;

/** Settings kept in the vault. Use inside {@link Transactions}. */
public interface SettingsRepository {

    /** The stored Ollama address and model, or the defaults if none were saved. */
    OllamaEndpoint ollamaEndpoint();

    void saveOllamaEndpoint(OllamaEndpoint endpoint);

    /** The stored factor weights, or the defaults if none were saved (SRS-29). */
    Weights weights();

    void saveWeights(Weights weights);

    /** The stored schedule, or {@link Schedule#off} if none was saved (SRS-20). */
    Schedule schedule(Workflow workflow);

    void saveSchedule(Workflow workflow, Schedule schedule);
}
