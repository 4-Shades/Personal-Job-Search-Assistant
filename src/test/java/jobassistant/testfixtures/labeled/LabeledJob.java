package jobassistant.testfixtures.labeled;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** One labeled job description: {@code jd-NN.txt} plus {@code jd-NN.labels.json}. */
public record LabeledJob(String id, String description, JobLabels labels) {

    /** Class path folder of the labeled sample. */
    public static final String DEFAULT_RESOURCE = "/jobs/labeled";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Loads the sample from {@code -Djobs.dir} if set, otherwise from the class path
     * folder {@value #DEFAULT_RESOURCE}.
     */
    public static List<LabeledJob> loadSample() {
        String override = System.getProperty("jobs.dir");
        return loadAll(override != null ? Path.of(override) : classPathFolder(DEFAULT_RESOURCE));
    }

    /** Loads every {@code jd-*.txt} that has a matching labels file, sorted by id. */
    public static List<LabeledJob> loadAll(Path folder) {
        List<LabeledJob> jobs = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path text : files.filter(p -> p.getFileName().toString().matches("jd-.+\\.txt")).sorted().toList()) {
                String id = text.getFileName().toString().replaceFirst("\\.txt$", "");
                Path labelsFile = folder.resolve(id + ".labels.json");
                if (Files.exists(labelsFile)) {
                    jobs.add(new LabeledJob(
                            id,
                            Files.readString(text, StandardCharsets.UTF_8),
                            MAPPER.readValue(labelsFile.toFile(), JobLabels.class)));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read labeled jobs from " + folder, e);
        }
        return List.copyOf(jobs);
    }

    private static Path classPathFolder(String resource) {
        URL url = LabeledJob.class.getResource(resource);
        if (url == null) {
            throw new IllegalStateException("Missing test resource folder " + resource);
        }
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Bad resource URL " + url, e);
        }
    }
}
