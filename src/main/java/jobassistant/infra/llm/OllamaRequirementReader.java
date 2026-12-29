package jobassistant.infra.llm;

import dev.langchain4j.exception.LangChain4jException;
import dev.langchain4j.exception.ModelNotFoundException;
import dev.langchain4j.exception.TimeoutException;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.RequirementReader;
import jobassistant.domain.job.JobAnalysis;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;

/**
 * Reads requirements with the local Ollama model: planted instructions left out, prompt and schema, one call, Bean Validation,
 * then the deterministic post-processing of decision 0002.
 */
public final class OllamaRequirementReader implements RequirementReader {

    /**
     * The most characters of a description sent to the model, about 5,000 tokens. Ollama silently
     * drops the start of a prompt that does not fit the context window, so it is cut here instead.
     */
    static final int MAX_DESCRIPTION = 20_000;

    /** Stops a model that repeats itself without end. A normal answer takes a few hundred tokens. */
    private static final int MAX_OUTPUT_TOKENS = 2_048;

    private final Function<OllamaSettings, ChatModel> models;
    private final ExtractionPrompt prompt = ExtractionPrompt.load();
    private final ExtractionPostProcessor postProcessor = new ExtractionPostProcessor(TechnologyDictionary.load());

    public OllamaRequirementReader() {
        this(OllamaRequirementReader::chatModel);
    }

    /** With another way to get the model, for tests. */
    public OllamaRequirementReader(Function<OllamaSettings, ChatModel> models) {
        this.models = Objects.requireNonNull(models, "models");
    }

    static ChatModel chatModel(OllamaSettings settings) {
        return OllamaChatModel.builder()
                .baseUrl(settings.baseUrl())
                .modelName(settings.modelName())
                .timeout(settings.timeout())
                .temperature(settings.temperature())
                .seed(settings.seed())
                .numCtx(settings.contextWindow())
                .numPredict(MAX_OUTPUT_TOKENS)
                .maxRetries(0)
                .logRequests(false)
                .logResponses(false)
                .build();
    }

    @Override
    public Reply read(OllamaEndpoint endpoint, String description, int attempt) {
        PlantedInstructions.Result cleaned = PlantedInstructions.remove(description);
        boolean whole = cleaned.text().length() <= MAX_DESCRIPTION;
        String text = whole ? cleaned.text() : beginning(cleaned.text());
        ExtractionAttempt result;
        try {
            result = new RequirementExtractor(models.apply(OllamaSettings.from(endpoint)), prompt)
                    .extract(text, attempt);
        } catch (RuntimeException e) {
            // LangChain4j wraps a refused connection in a plain RuntimeException, not its own type.
            if (e instanceof LangChain4jException || hasCause(e, IOException.class)) {
                throw unavailable(endpoint, e);
            }
            throw e;
        }
        if (result.requirements().isEmpty()) {
            return new Reply.Invalid(result.problems());
        }
        JobAnalysis analysis = toAnalysis(
                postProcessor.process(text, result.requirements().get()).requirements());
        if (analysis.requirements().stream().noneMatch(JobRequirement::required)) {
            // Saved as it is, a job whose requirements were lost or suppressed would look like a perfect match.
            return new Reply.Invalid(List.of("no required items found in the description"));
        }
        return new Reply.Valid(analysis, whole, !cleaned.removed().isEmpty());
    }

    /** Up to the last line or word that fits, so no word is cut in two. */
    private static String beginning(String description) {
        String cut = description.substring(0, MAX_DESCRIPTION);
        int end = Math.max(cut.lastIndexOf('\n'), cut.lastIndexOf(' '));
        return end > 0 ? cut.substring(0, end) : cut;
    }

    private static JobAnalysis toAnalysis(ExtractedJobRequirements found) {
        List<JobRequirement> requirements = new ArrayList<>();
        add(requirements, RequirementCategory.SKILL, found.requiredSkills(), found.preferredSkills());
        add(requirements, RequirementCategory.TECHNOLOGY, found.requiredTechnologies(),
                found.preferredTechnologies());
        add(requirements, RequirementCategory.QUALIFICATION, found.requiredQualifications(),
                found.preferredQualifications());
        return new JobAnalysis(found.workArrangement(), found.minimumYears(), found.deadlineDate(), requirements);
    }

    private static void add(List<JobRequirement> all, RequirementCategory category, List<String> required,
            List<String> preferred) {
        required.forEach(text -> all.add(JobRequirement.required(category, text)));
        preferred.forEach(text -> all.add(JobRequirement.preferred(category, text)));
    }

    private static LlmUnavailableException unavailable(OllamaEndpoint endpoint, RuntimeException failure) {
        if (failure instanceof ModelNotFoundException) {
            return new LlmUnavailableException("The model " + endpoint.model()
                    + " is not installed. Run this command: ollama pull " + endpoint.model(), failure);
        }
        if (hasCause(failure, ConnectException.class)) {
            return new LlmUnavailableException("Ollama did not answer at " + endpoint.address()
                    + ". Start Ollama, then analyze the job again.", failure);
        }
        if (failure instanceof TimeoutException || hasCause(failure, HttpTimeoutException.class)) {
            return new LlmUnavailableException("The model " + endpoint.model()
                    + " did not finish in time. Try again, or choose a smaller model in Settings.", failure);
        }
        return new LlmUnavailableException("Ollama reported an error for the model " + endpoint.model()
                + ". Check Ollama, then analyze the job again.", failure);
    }

    private static boolean hasCause(Throwable failure, Class<? extends Throwable> type) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
