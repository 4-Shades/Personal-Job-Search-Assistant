package jobassistant.app.port;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What is read from one selected repository (SRS-5).
 *
 * @param languages bytes of code per language, largest first
 */
public record RepositoryDetails(String fullName, String name, Optional<String> description, List<String> topics,
        Map<String, Long> languages, Optional<String> readme) {

    public RepositoryDetails {
        Objects.requireNonNull(fullName, "fullName");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        topics = List.copyOf(topics);
        Map<String, Long> ordered = new LinkedHashMap<>();
        languages.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .forEach(entry -> ordered.put(entry.getKey(), entry.getValue()));
        languages = Collections.unmodifiableMap(ordered);
        Objects.requireNonNull(readme, "readme");
    }
}
