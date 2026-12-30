package jobassistant.infra.llm;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Known technology names (R4 in the phase 2 spike results), used to move tools the
 * model listed as skills into the technologies list, which feeds factor T.
 *
 * <p>The list lives in {@code /technologies.txt}, one name per line. An item
 * matches when it equals a name after normalization, or equals one once trailing
 * version numbers are removed, so "Java 17" and "Windows 10/11" match "Java" and
 * "Windows", while "Windows troubleshooting" does not.
 */
public final class TechnologyDictionary {

    private static final String RESOURCE = "/technologies.txt";

    private final Set<String> names;

    private TechnologyDictionary(Set<String> names) {
        this.names = Set.copyOf(names);
    }

    public static TechnologyDictionary load() {
        return new TechnologyDictionary(knownNames().stream().map(TechnologyDictionary::normalize)
                .collect(Collectors.toSet()));
    }

    /** The names as the list writes them, such as "Node.js". */
    public static Set<String> knownNames() {
        try (InputStream in = TechnologyDictionary.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing resource " + RESOURCE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip)
                    .filter(name -> !name.isEmpty() && !name.startsWith("#")).collect(Collectors.toUnmodifiableSet());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + RESOURCE, e);
        }
    }

    public boolean isTechnology(String item) {
        String normalized = normalize(item);
        return names.contains(normalized) || names.contains(withoutVersion(normalized));
    }

    static String normalize(String text) {
        return String.join(" ", Terms.tokens(text));
    }

    private static String withoutVersion(String normalized) {
        List<String> tokens = List.of(normalized.split(" "));
        int end = tokens.size();
        while (end > 1 && tokens.get(end - 1).matches("[0-9.]+")) {
            end--;
        }
        return String.join(" ", tokens.subList(0, end));
    }
}
