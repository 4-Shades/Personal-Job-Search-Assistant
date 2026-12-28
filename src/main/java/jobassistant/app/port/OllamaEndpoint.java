package jobassistant.app.port;

import java.net.URI;
import java.util.Locale;
import java.util.Objects;

/** Where the local Ollama server is and which model to use (SRS-2). Stored in the vault. */
public record OllamaEndpoint(URI address, String model) {

    public static final URI DEFAULT_ADDRESS = URI.create("http://localhost:11434");
    public static final String DEFAULT_MODEL = "llama3.2:3b";

    public OllamaEndpoint {
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(model, "model");
        String scheme = address.getScheme() == null ? "" : address.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IllegalArgumentException("The Ollama address must start with http:// or https://");
        }
        if (address.getHost() == null) {
            throw new IllegalArgumentException("The Ollama address must include a host, such as localhost");
        }
        String text = address.toString();
        while (text.endsWith("/")) {
            text = text.substring(0, text.length() - 1);
        }
        address = URI.create(text);
        model = model.strip();
        if (model.isEmpty()) {
            throw new IllegalArgumentException("The model name must not be blank");
        }
        if (model.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("The model name must not contain spaces");
        }
    }

    public static OllamaEndpoint defaults() {
        return new OllamaEndpoint(DEFAULT_ADDRESS, DEFAULT_MODEL);
    }

    /** From what the user typed. The message of the exception is written for the user. */
    public static OllamaEndpoint parse(String address, String model) {
        Objects.requireNonNull(address, "address");
        URI uri;
        try {
            uri = URI.create(address.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("The Ollama address is not a valid web address", e);
        }
        return new OllamaEndpoint(uri, model);
    }
}
