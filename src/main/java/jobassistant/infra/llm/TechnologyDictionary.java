package jobassistant.infra.llm;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
        try (InputStream in = TechnologyDictionary.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing resource " + RESOURCE);
            }
            Set<String> names = new HashSet<>();
            var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String name = line.strip();
                if (!name.isEmpty() && !name.startsWith("#")) {
                    names.add(normalize(name));
                }
            }
            return new TechnologyDictionary(names);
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
