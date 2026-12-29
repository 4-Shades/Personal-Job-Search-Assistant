package jobassistant.testfixtures;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.ollama.OllamaChatRequestParameters;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * A {@link ChatModel} that returns scripted replies in order and records every
 * request, so tests can check prompts and retry behavior without Ollama.
 */
public final class ScriptedChatModel implements ChatModel {

    private final Deque<String> replies = new ArrayDeque<>();
    private final List<ChatRequest> requests = new ArrayList<>();

    public static ScriptedChatModel replying(String... replies) {
        var model = new ScriptedChatModel();
        for (String reply : replies) {
            model.replies.add(reply);
        }
        return model;
    }

    @Override
    public ChatResponse doChat(ChatRequest request) {
        requests.add(request);
        if (replies.isEmpty()) {
            throw new IllegalStateException("ScriptedChatModel has no reply left for request " + requests.size());
        }
        return ChatResponse.builder().aiMessage(AiMessage.from(replies.removeFirst())).build();
    }

    /** Ollama's parameter type, so options such as the seed are kept in the recorded request. */
    @Override
    public ChatRequestParameters defaultRequestParameters() {
        return OllamaChatRequestParameters.builder().build();
    }

    @Override
    public Set<Capability> supportedCapabilities() {
        return Set.of(Capability.RESPONSE_FORMAT_JSON_SCHEMA);
    }

    public List<ChatRequest> requests() {
        return List.copyOf(requests);
    }

    public ChatRequest lastRequest() {
        if (requests.isEmpty()) {
            throw new IllegalStateException("No request was made");
        }
        return requests.getLast();
    }
}
