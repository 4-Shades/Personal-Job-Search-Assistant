package jobassistant.infra.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import dev.langchain4j.model.ollama.OllamaChatRequestParameters;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;

/**
 * Extracts typed requirements from one job description with one LLM call (SRS-21).
 *
 * <p>Each call returns an {@link ExtractionAttempt}: valid output is parsed and
 * passes Bean Validation, anything else is reported with its problems. Retrying
 * and flagging for manual review (SRS-23) belong to {@code AnalyzeJob}.
 *
 * <p>Requests carry no tools, so model output can only ever become data (SRS-25).
 */
public final class RequirementExtractor {

    private static final ValidatorFactory VALIDATOR_FACTORY = Validation.byDefaultProvider()
            .configure()
            .messageInterpolator(new ParameterMessageInterpolator())
            .buildValidatorFactory();

    private static final double RETRY_TEMPERATURE = 0.3;
    private static final int RETRY_SEED = 1_000;

    private final ChatModel model;
    private final ExtractionPrompt prompt;
    private final ObjectMapper mapper;
    private final Validator validator;

    public RequirementExtractor(ChatModel model, ExtractionPrompt prompt) {
        this.model = Objects.requireNonNull(model, "model");
        this.prompt = Objects.requireNonNull(prompt, "prompt");
        this.mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        this.validator = VALIDATOR_FACTORY.getValidator();
    }

    /** An extractor that talks to the Ollama server described by {@code settings}. */
    public static RequirementExtractor forOllama(OllamaSettings settings) {
        return forOllama(settings, ExtractionPrompt.load());
    }

    /** As {@link #forOllama(OllamaSettings)}, with a given prompt version. */
    public static RequirementExtractor forOllama(OllamaSettings settings, ExtractionPrompt prompt) {
        return new RequirementExtractor(OllamaRequirementReader.chatModel(settings), prompt);
    }

    public ExtractionPrompt prompt() {
        return prompt;
    }

    /** Makes a first extraction call. Connection failures propagate to the caller. */
    public ExtractionAttempt extract(String jobDescription) {
        return extract(jobDescription, 1);
    }

    /**
     * Makes one extraction call. Extraction runs at temperature 0 with a fixed seed, so a plain
     * repeat would give the same invalid output again. Attempts after the first therefore use
     * another seed and a little randomness.
     */
    public ExtractionAttempt extract(String jobDescription, int attempt) {
        if (attempt < 1) {
            throw new IllegalArgumentException("Attempts are counted from 1, was " + attempt);
        }
        var parameters = OllamaChatRequestParameters.builder()
                .responseFormat(ResponseFormat.builder()
                        .type(ResponseFormatType.JSON)
                        .jsonSchema(prompt.schema())
                        .build());
        if (attempt > 1) {
            parameters.temperature(RETRY_TEMPERATURE).seed(RETRY_SEED + attempt);
        }
        ChatRequest request = ChatRequest.builder()
                .messages(
                        SystemMessage.from(prompt.system()),
                        UserMessage.from(prompt.user(jobDescription)))
                .parameters(parameters.build())
                .build();

        long start = System.nanoTime();
        String raw = model.chat(request).aiMessage().text();
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
        return parse(raw, elapsed);
    }

    ExtractionAttempt parse(String raw, Duration elapsed) {
        if (raw == null || raw.isBlank()) {
            return ExtractionAttempt.invalid(raw, List.of("empty output"), elapsed);
        }
        ExtractedJobRequirements value;
        try {
            value = mapper.readValue(raw, ExtractedJobRequirements.class);
        } catch (JsonProcessingException e) {
            return ExtractionAttempt.invalid(raw, List.of("not valid JSON for the schema: " + e.getOriginalMessage()),
                    elapsed);
        }
        if (value == null) {
            return ExtractionAttempt.invalid(raw, List.of("output was JSON null"), elapsed);
        }
        Set<ConstraintViolation<ExtractedJobRequirements>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            List<String> problems = violations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .sorted()
                    .toList();
            return ExtractionAttempt.invalid(raw, problems, elapsed);
        }
        return ExtractionAttempt.valid(raw, value, elapsed);
    }
}
