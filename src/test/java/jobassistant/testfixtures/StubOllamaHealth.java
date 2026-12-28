package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.List;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.OllamaHealth;
import jobassistant.app.port.OllamaStatus;

/** An {@link OllamaHealth} with a fixed answer, which records what was checked (TDD.md section 3). */
public final class StubOllamaHealth implements OllamaHealth {

    private volatile OllamaStatus status;
    private final List<OllamaEndpoint> checked = new ArrayList<>();

    private StubOllamaHealth(OllamaStatus status) {
        this.status = status;
    }

    public static StubOllamaHealth ready() {
        return new StubOllamaHealth(new OllamaStatus.Ready());
    }

    public static StubOllamaHealth unreachable() {
        return new StubOllamaHealth(new OllamaStatus.Unreachable("Connection refused"));
    }

    public static StubOllamaHealth modelMissing(String... installed) {
        return new StubOllamaHealth(new OllamaStatus.ModelMissing(List.of(installed)));
    }

    /** Changes the answer, for "start Ollama, then check again". */
    public void answer(OllamaStatus newStatus) {
        status = newStatus;
    }

    @Override
    public synchronized OllamaStatus check(OllamaEndpoint endpoint) {
        checked.add(endpoint);
        return status;
    }

    public synchronized List<OllamaEndpoint> checked() {
        return List.copyOf(checked);
    }
}
