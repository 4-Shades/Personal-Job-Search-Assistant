package jobassistant.infra.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.langchain4j.model.ollama.OllamaChatRequestParameters;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import jobassistant.app.port.DraftWriter;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.domain.document.Claim;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;

/**
 * Words bullets and letter sentences with the local Ollama model. The model sees only numbered facts
 * and answers with the numbers its sentences are based on. A number it makes up links to nothing, so that sentence is flagged.
 */
public final class OllamaDraftWriter implements DraftWriter {

    /** The current version of both prompts. */
    static final String VERSION = "v0";

    private static final double RETRY_TEMPERATURE = 0.3;
    private static final int RETRY_SEED = 1_000;
    /** Keeps the facts and the answer within the context window. */
    private static final int MAX_FACT = 600;
    private static final Pattern TAG_IN_TEXT = Pattern.compile("(?i)<\\s*(/?)\\s*facts\\s*>");
    private static final JsonSchema SCHEMA = schema();

    private final Function<OllamaSettings, ChatModel> models;
    private final ObjectMapper mapper = new ObjectMapper();
    private final String bulletPrompt = prompt("draft-bullets-");
    private final String letterPrompt = prompt("draft-letter-");

    public OllamaDraftWriter() {
        this(OllamaRequirementReader::chatModel);
    }

    /** With another way to get the model, for tests. */
    public OllamaDraftWriter(Function<OllamaSettings, ChatModel> models) {
        this.models = Objects.requireNonNull(models, "models");
    }

    @Override
    public Reply bullets(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
        return ask(endpoint, bulletPrompt, items, attempt);
    }

    @Override
    public Reply letter(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
        return ask(endpoint, letterPrompt, items, attempt);
    }

    /** As for reading requirements, a retry needs another seed or it would give the same answer. */
    private Reply ask(OllamaEndpoint endpoint, String system, List<EvidenceItem> items, int attempt) {
        if (attempt < 1) {
            throw new IllegalArgumentException("Attempts are counted from 1, was " + attempt);
        }
        var parameters = OllamaChatRequestParameters.builder()
                .responseFormat(ResponseFormat.builder().type(ResponseFormatType.JSON).jsonSchema(SCHEMA).build());
        if (attempt > 1) {
            parameters.temperature(RETRY_TEMPERATURE).seed(RETRY_SEED + attempt);
        }
        ChatRequest request = ChatRequest.builder()
                .messages(SystemMessage.from(system), UserMessage.from(facts(items)))
                .parameters(parameters.build())
                .build();
        String raw = OllamaFailures.translate(endpoint, "generate the documents again",
                () -> models.apply(OllamaSettings.from(endpoint)).chat(request).aiMessage().text());
        return parse(raw, items);
    }

    private Reply parse(String raw, List<EvidenceItem> items) {
        JsonNode sentences;
        try {
            sentences = mapper.readTree(raw == null ? "" : raw).path("sentences");
        } catch (JsonProcessingException e) {
            return new Reply.Invalid(List.of("not valid JSON: " + e.getOriginalMessage()));
        }
        List<Sentence> written = new ArrayList<>();
        for (JsonNode sentence : sentences) {
            String text = sentence.path("text").asText("").strip().replaceAll("\\s+", " ");
            if (text.isEmpty() || text.length() > Claim.MAX_LENGTH) {
                continue;
            }
            Set<EvidenceId> evidence = new HashSet<>();
            for (JsonNode number : sentence.path("facts")) {
                int index = number.asInt(0) - 1;
                if (index >= 0 && index < items.size()) {
                    evidence.add(items.get(index).id());
                }
            }
            written.add(new Sentence(text, evidence));
        }
        return written.isEmpty() ? new Reply.Invalid(List.of("no sentences in the output")) : new Reply.Written(written);
    }

    private static String facts(List<EvidenceItem> items) {
        StringBuilder facts = new StringBuilder("<facts>\n");
        for (int i = 0; i < items.size(); i++) {
            facts.append(i + 1).append(". ")
                    .append(data(beginning(items.get(i).text().replaceAll("\\s+", " ")))).append('\n');
        }
        return facts.append("</facts>").toString();
    }

    /** Text that cannot close its data block early. */
    private static String data(String text) {
        return TAG_IN_TEXT.matcher(text).replaceAll("[$1facts]");
    }

    /** Up to the last word that fits, so no word is cut in two. */
    private static String beginning(String text) {
        if (text.length() <= MAX_FACT) {
            return text;
        }
        int end = text.lastIndexOf(' ', MAX_FACT);
        return text.substring(0, end > 0 ? end : MAX_FACT);
    }

    private static JsonSchema schema() {
        JsonObjectSchema sentence = JsonObjectSchema.builder()
                .addProperty("facts", JsonArraySchema.builder().description("Numbers of the facts it is based on")
                        .items(JsonIntegerSchema.builder().build()).build())
                .addStringProperty("text", "The sentence")
                .required("facts", "text")
                .additionalProperties(false)
                .build();
        return JsonSchema.builder().name("Draft").rootElement(JsonObjectSchema.builder()
                .addProperty("sentences", JsonArraySchema.builder().items(sentence).build())
                .required("sentences")
                .additionalProperties(false)
                .build()).build();
    }

    private static String prompt(String name) {
        String resource = "/prompts/" + name + VERSION + ".txt";
        try (InputStream in = OllamaDraftWriter.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing resource " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read prompt resource " + resource, e);
        }
    }
}
