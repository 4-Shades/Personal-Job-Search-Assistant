package jobassistant.testfixtures;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An Ollama server on a loopback port that answers like a model which claims too much, and records
 * what it is sent. Extraction answers with the given reply, after one unusable answer. Drafting
 * returns the facts, and adds {@link #INFLATED} to the first one.
 */
public final class FakeOllama implements AutoCloseable {

    /** A claim no evidence supports. */
    public static final String INFLATED = "and earned the AWS Certified Developer certification";

    private static final Pattern FACT = Pattern.compile("(?m)^(\\d+)\\. (.+)$");

    private final HttpServer server;
    private final ObjectMapper mapper = new ObjectMapper();
    private final String extraction;
    private final List<String> requests = new ArrayList<>();
    private boolean refusedOnce;

    public FakeOllama(String extraction) {
        this.extraction = extraction;
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", this::answer);
        server.start();
    }

    public String address() {
        return "http://127.0.0.1:" + port();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    /** Every request body, in order. */
    public synchronized List<String> requests() {
        return List.copyOf(requests);
    }

    private synchronized void answer(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        requests.add(body);
        String reply = exchange.getRequestURI().getPath().equals("/api/tags")
                ? "{\"models\":[{\"name\":\"llama3.2:3b\",\"model\":\"llama3.2:3b\"}]}"
                : mapper.writeValueAsString(Map.of("model", "llama3.2:3b", "created_at", "2026-12-30T00:00:00Z",
                        "message", Map.of("role", "assistant", "content", content(mapper.readTree(body))),
                        "done", true));
        byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private String content(JsonNode request) throws IOException {
        String system = request.path("messages").path(0).path("content").asText();
        if (!system.contains("job candidate")) {
            if (!refusedOnce) {
                refusedOnce = true;
                return ExtractionReplies.PROSE;
            }
            return extraction;
        }
        boolean letter = system.contains("cover letter");
        List<Map<String, Object>> sentences = new ArrayList<>();
        Matcher fact = FACT.matcher(request.path("messages").path(1).path("content").asText());
        while (fact.find()) {
            String text = letter ? sentence(fact.group(2)) : fact.group(2);
            sentences.add(Map.of("facts", List.of(Integer.parseInt(fact.group(1))),
                    "text", sentences.isEmpty() ? text + " " + INFLATED : text));
        }
        return mapper.writeValueAsString(Map.of("sentences", sentences));
    }

    private static String sentence(String fact) {
        return fact.split(" ").length < 4 ? "I have experience with " + fact
                : "I " + fact.substring(0, 1).toLowerCase(java.util.Locale.ROOT) + fact.substring(1);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
