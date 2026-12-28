package jobassistant.app.setup;

import static org.assertj.core.api.Assertions.assertThat;

import jobassistant.app.port.OllamaEndpoint;
import jobassistant.testfixtures.StubOllamaHealth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 3. SRS-3: say what is wrong and show setup steps instead of failing (V14). */
@Tag("usecase")
@Tag("SRS-3")
@Tag("V14")
@DisplayName("Check Ollama")
class CheckOllamaTest {

    private static final OllamaEndpoint ENDPOINT = OllamaEndpoint.defaults();

    @Test
    @DisplayName("Scenario: Ollama is not running: says it cannot be reached and shows the steps to start it")
    void unreachableGivesStartSteps() {
        OllamaGuidance guidance = new CheckOllama(StubOllamaHealth.unreachable()).check(ENDPOINT);

        assertThat(guidance.ready()).isFalse();
        assertThat(guidance.summary()).isEqualTo("Ollama cannot be reached at http://localhost:11434.");
        assertThat(guidance.steps())
                .anyMatch(step -> step.contains("https://ollama.com/download"))
                .anyMatch(step -> step.contains("ollama serve"))
                .anyMatch(step -> step.contains("ollama pull llama3.2:3b"));
    }

    @Test
    @DisplayName("Scenario: the model has not been pulled: says so and shows the pull command")
    void modelMissingGivesPullCommand() {
        OllamaGuidance guidance = new CheckOllama(StubOllamaHealth.modelMissing("qwen2.5:3b")).check(ENDPOINT);

        assertThat(guidance.ready()).isFalse();
        assertThat(guidance.summary()).isEqualTo("Ollama is running, but the model llama3.2:3b is not installed.");
        assertThat(guidance.steps()).first().isEqualTo("Run this command: ollama pull llama3.2:3b");
        assertThat(guidance.steps()).anyMatch(step -> step.contains("qwen2.5:3b"));
    }

    @Test
    @DisplayName("a missing model with no other models installed suggests only the pull command")
    void modelMissingNoOthers() {
        OllamaGuidance guidance = new CheckOllama(StubOllamaHealth.modelMissing()).check(ENDPOINT);

        assertThat(guidance.steps()).containsExactly("Run this command: ollama pull llama3.2:3b");
    }

    @Test
    @DisplayName("a ready Ollama gives no steps")
    void readyGivesNoSteps() {
        OllamaGuidance guidance = new CheckOllama(StubOllamaHealth.ready()).check(ENDPOINT);

        assertThat(guidance.ready()).isTrue();
        assertThat(guidance.summary()).isEqualTo("Ollama is running at http://localhost:11434 with llama3.2:3b.");
        assertThat(guidance.steps()).isEmpty();
    }

    @Test
    @Tag("SRS-2")
    @DisplayName("checks the configured address and model")
    void usesConfiguredEndpoint() {
        StubOllamaHealth health = StubOllamaHealth.ready();
        OllamaEndpoint other = OllamaEndpoint.parse("http://127.0.0.1:11500", "llama3.2:3b");

        new CheckOllama(health).check(other);

        assertThat(health.checked()).containsExactly(other);
    }
}
