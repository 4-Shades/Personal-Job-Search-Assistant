package jobassistant.infra.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.OllamaHealth;
import jobassistant.app.port.OllamaStatus;

/**
 * Asks Ollama for its installed models with {@code GET /api/tags} (SRS-3). Any failure becomes
 * {@link OllamaStatus.Unreachable}, never an exception. No proxy is used: Ollama is local.
 */
public final class OllamaHealthCheck implements OllamaHealth {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(3);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Duration timeout;
    private final HttpClient client;

    public OllamaHealthCheck() {
        this(DEFAULT_TIMEOUT);
    }

    public OllamaHealthCheck(Duration timeout) {
        this.timeout = Objects.requireNonNull(timeout, "timeout");
        this.client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .proxy(HttpClient.Builder.NO_PROXY)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public OllamaStatus check(OllamaEndpoint endpoint) {
        Objects.requireNonNull(endpoint, "endpoint");
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint.address() + "/api/tags"))
                .timeout(timeout)
                .GET()
                .build();
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            return new OllamaStatus.Unreachable("Ollama did not answer within " + timeout.toSeconds() + " seconds");
        } catch (ConnectException e) {
            return new OllamaStatus.Unreachable("Nothing is listening at this address");
        } catch (IOException e) {
            return new OllamaStatus.Unreachable("The connection failed: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new OllamaStatus.Unreachable("The check was interrupted");
        }
        if (response.statusCode() != 200) {
            return new OllamaStatus.Unreachable("Ollama answered with HTTP status " + response.statusCode());
        }
        List<String> installed = installedModels(response.body());
        if (installed == null) {
            return new OllamaStatus.Unreachable("The server at this address did not answer like Ollama");
        }
        boolean found = installed.stream().anyMatch(name -> matches(name, endpoint.model()));
        return found ? new OllamaStatus.Ready() : new OllamaStatus.ModelMissing(installed);
    }

    /** The model names, or null if the body is not Ollama's answer. */
    private static List<String> installedModels(String body) {
        JsonNode models;
        try {
            models = JSON.readTree(body).get("models");
        } catch (JsonProcessingException e) {
            return null;
        }
        if (models == null || !models.isArray()) {
            return null;
        }
        List<String> names = new ArrayList<>();
        for (JsonNode model : models) {
            JsonNode name = model.get("name");
            if (name != null && name.isTextual()) {
                names.add(name.asText());
            }
        }
        return names;
    }

    /** As in Ollama, a name without a tag means the {@code latest} tag. */
    private static boolean matches(String installed, String wanted) {
        return installed.equals(wanted) || (!wanted.contains(":") && installed.equals(wanted + ":latest"));
    }
}
