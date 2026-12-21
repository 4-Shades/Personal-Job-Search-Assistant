package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import jobassistant.testfixtures.labeled.ExtractionScore;
import jobassistant.testfixtures.labeled.LabeledJob;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Phase 2 extraction spike (TDD.md slice 0.1): measures how well the local model
 * extracts requirements from the labeled sample. It reports and does not gate.
 *
 * <p>Run with {@code mvnw test -Pllm}. Options: {@code -Dollama.model=qwen2.5:3b},
 * {@code -Dollama.baseUrl=...}, {@code -Djobs.dir=path/to/real/sample}. The
 * report goes to {@code target/extraction-spike/}.
 */
@Tag("llm")
@DisplayName("Extraction spike")
class ExtractionSpikeTest {

    /** "Retry up to two times" (SRS-23, assumption A3): 3 attempts in total. */
    private static final int MAX_ATTEMPTS = 3;

    /** SRS-76 target, shown in the report for comparison. */
    private static final double TARGET_RECALL = 0.90;

    /** SRS-73 target per extraction, shown in the report for comparison. */
    private static final Duration TARGET_TIME = Duration.ofSeconds(60);

    private record JobResult(String id, int attempts, boolean firstAttemptValid, boolean valid,
            Duration firstCall, Duration total, ExtractionScore score, List<String> lastProblems,
            String lastRawOutput) {
    }

    @Test
    @DisplayName("measures recall and time on the labeled sample")
    void measure() throws IOException {
        OllamaSettings settings = OllamaSettings.fromSystemProperties();
        String digest = modelDigest(settings);
        List<LabeledJob> sample = LabeledJob.loadSample();
        assertThat(sample).as("labeled sample").isNotEmpty();

        RequirementExtractor extractor = RequirementExtractor.forOllama(settings);

        // The first call loads the model into memory. Time it separately.
        Duration warmUp = extractor.extract(sample.getFirst().description()).elapsed();

        List<JobResult> results = new ArrayList<>();
        for (LabeledJob job : sample) {
            results.add(run(extractor, job));
            System.out.printf("%s done%n", job.id());
        }

        String report = report(settings, digest, extractor.prompt().version(), sample.size(), warmUp, results);
        String modelSlug = settings.modelName().replaceAll("[^A-Za-z0-9.]+", "_");
        Path out = Path.of("target", "extraction-spike", "report-" + modelSlug + ".md");
        Path rawDir = out.resolveSibling("raw-" + modelSlug);
        Files.createDirectories(rawDir);
        Files.writeString(out, report, StandardCharsets.UTF_8);
        for (JobResult r : results) {
            Files.writeString(rawDir.resolve(r.id() + ".json"),
                    r.lastRawOutput() == null ? "" : r.lastRawOutput(), StandardCharsets.UTF_8);
        }
        System.out.println(report);
        System.out.println("Report written to " + out.toAbsolutePath());

        assertThat(results).hasSize(sample.size());
    }

    private static JobResult run(RequirementExtractor extractor, LabeledJob job) {
        Duration total = Duration.ZERO;
        Duration first = null;
        ExtractionAttempt attempt = null;
        int attempts = 0;
        boolean firstValid = false;
        while (attempts < MAX_ATTEMPTS) {
            attempt = extractor.extract(job.description());
            attempts++;
            total = total.plus(attempt.elapsed());
            if (first == null) {
                first = attempt.elapsed();
                firstValid = attempt.isValid();
            }
            if (attempt.isValid()) {
                break;
            }
        }
        ExtractionScore score = attempt.requirements()
                .map(r -> ExtractionScore.of(job.labels(), r))
                .orElseGet(() -> ExtractionScore.failed(job.labels()));
        return new JobResult(job.id(), attempts, firstValid, attempt.isValid(), first, total, score,
                attempt.problems(), attempt.rawOutput());
    }

    private static String modelDigest(OllamaSettings settings) {
        try {
            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(settings.baseUrl() + "/api/tags"))
                            .timeout(Duration.ofSeconds(10)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            JsonNode models = new ObjectMapper().readTree(response.body()).path("models");
            for (JsonNode model : models) {
                if (settings.modelName().equals(model.path("name").asText())
                        || settings.modelName().equals(model.path("model").asText())) {
                    return model.path("digest").asText();
                }
            }
            return fail("Model %s is not pulled. Run: ollama pull %s", settings.modelName(), settings.modelName());
        } catch (IOException e) {
            return fail("Ollama is not reachable at %s. Start Ollama or pass -Dollama.baseUrl. (%s)",
                    settings.baseUrl(), e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return fail("Interrupted while contacting Ollama");
        }
    }

    private static String report(OllamaSettings settings, String digest, String promptVersion, int sampleSize,
            Duration warmUp, List<JobResult> results) {
        int reqLabels = sum(results, r -> r.score().requiredLabels());
        int reqFound = sum(results, r -> r.score().requiredFound());
        int reqStrict = sum(results, r -> r.score().requiredFoundStrict());
        int asPreferred = sum(results, r -> r.score().requiredFoundOnlyAsPreferred());
        int prefLabels = sum(results, r -> r.score().preferredLabels());
        int prefFound = sum(results, r -> r.score().preferredFound());
        int qualLabels = sum(results, r -> r.score().qualificationLabels());
        int qualFound = sum(results, r -> r.score().qualificationsFound());
        int extras = sum(results, r -> r.score().extras().size());
        int extractedRequired = reqFound + extras;
        int years = count(results, r -> r.score().yearsCorrect());
        int arrangement = count(results, r -> r.score().arrangementCorrect());
        int deadline = count(results, r -> r.score().deadlineCorrect());
        int firstValid = count(results, JobResult::firstAttemptValid);
        int valid = count(results, JobResult::valid);
        List<Duration> firstCalls = results.stream().map(JobResult::firstCall).sorted().toList();
        Duration mean = firstCalls.stream().reduce(Duration.ZERO, Duration::plus).dividedBy(firstCalls.size());
        Duration median = firstCalls.get(firstCalls.size() / 2);
        Duration max = firstCalls.getLast();
        Duration slowestTotal = results.stream().map(JobResult::total).max(Comparator.naturalOrder()).orElseThrow();

        double recall = ratio(reqFound, reqLabels);
        var out = new StringBuilder();
        line(out, "# Extraction spike report");
        line(out, "");
        line(out, "| | |");
        line(out, "|---|---|");
        line(out, "| Run | " + LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).substring(0, 19) + " |");
        line(out, "| Model | `" + settings.modelName() + "` |");
        line(out, "| Model digest | `" + digest + "` |");
        line(out, "| Prompt | " + promptVersion + " |");
        line(out, "| Settings | temperature " + settings.temperature() + ", seed " + settings.seed()
                + ", context " + settings.contextWindow() + " |");
        line(out, "| Sample | " + sampleSize + " descriptions from `" + System.getProperty("jobs.dir", LabeledJob.DEFAULT_RESOURCE) + "` |");
        line(out, "");
        line(out, "## Summary");
        line(out, "");
        line(out, "| Measure | Result | Target |");
        line(out, "|---|---|---|");
        line(out, "| **Required skill recall (SRS-76)** | **" + pct(recall) + "** (" + reqFound + " of " + reqLabels
                + ") | " + pct(TARGET_RECALL) + (recall >= TARGET_RECALL ? " met" : " not met") + " |");
        line(out, "| Required recall in the right list (skills vs technologies) | " + pct(ratio(reqStrict, reqLabels))
                + " | Informational |");
        line(out, "| Required items extracted only as preferred | " + asPreferred + " | |");
        line(out, "| Extracted required items matching no label | " + extras + " of " + extractedRequired
                + " (" + pct(ratio(extras, extractedRequired)) + ") | |");
        line(out, "| Preferred recall | " + pct(ratio(prefFound, prefLabels)) + " (" + prefFound + " of " + prefLabels + ") | |");
        line(out, "| Required qualification recall | " + pct(ratio(qualFound, qualLabels)) + " (" + qualFound + " of " + qualLabels + ") | |");
        line(out, "| Minimum years correct | " + years + " of " + results.size() + " | |");
        line(out, "| Work arrangement correct | " + arrangement + " of " + results.size() + " | |");
        line(out, "| Deadline correct | " + deadline + " of " + results.size() + " | |");
        line(out, "| Valid on first attempt | " + firstValid + " of " + results.size() + " | |");
        line(out, "| Valid within " + MAX_ATTEMPTS + " attempts | " + valid + " of " + results.size() + " | |");
        line(out, "| Time per extraction (first attempt) | mean " + secs(mean) + ", median " + secs(median)
                + ", max " + secs(max) + " | " + secs(TARGET_TIME) + (max.compareTo(TARGET_TIME) <= 0 ? " met" : " not met") + " |");
        line(out, "| Slowest job including retries | " + secs(slowestTotal) + " | |");
        line(out, "| Warm-up call (loads the model) | " + secs(warmUp) + " | |");
        line(out, "");
        line(out, "## Per description");
        line(out, "");
        line(out, "| Job | Recall | Strict | Pref | Years | Arr. | Deadline | Attempts | Time | Missed required | Extras |");
        line(out, "|---|---|---|---|---|---|---|---|---|---|---|");
        for (JobResult r : results) {
            ExtractionScore s = r.score();
            line(out, "| " + r.id()
                    + " | " + s.requiredFound() + "/" + s.requiredLabels()
                    + " | " + s.requiredFoundStrict() + "/" + s.requiredLabels()
                    + " | " + s.preferredFound() + "/" + s.preferredLabels()
                    + " | " + mark(s.yearsCorrect())
                    + " | " + mark(s.arrangementCorrect())
                    + " | " + mark(s.deadlineCorrect())
                    + " | " + r.attempts() + (r.valid() ? "" : " (all invalid)")
                    + " | " + secs(r.total())
                    + " | " + escape(String.join(", ", s.missedRequired()))
                    + " | " + escape(String.join(", ", s.extras())) + " |");
        }
        List<JobResult> invalid = results.stream().filter(r -> !r.valid()).toList();
        if (!invalid.isEmpty()) {
            line(out, "");
            line(out, "## Invalid output");
            line(out, "");
            for (JobResult r : invalid) {
                line(out, "- " + r.id() + ": " + escape(String.join("; ", r.lastProblems())));
            }
        }
        return out.toString();
    }

    private static int sum(List<JobResult> results, ToIntFunction<JobResult> f) {
        return results.stream().mapToInt(f).sum();
    }

    private static int count(List<JobResult> results, Predicate<JobResult> f) {
        return (int) results.stream().filter(f).count();
    }

    private static double ratio(int part, int whole) {
        return whole == 0 ? 0 : (double) part / whole;
    }

    private static String pct(double value) {
        return String.format(Locale.ROOT, "%.1f%%", value * 100);
    }

    private static String secs(Duration d) {
        return String.format(Locale.ROOT, "%.1f s", d.toMillis() / 1000.0);
    }

    private static String mark(boolean ok) {
        return ok ? "yes" : "**no**";
    }

    private static String escape(String text) {
        return text.replace("|", "\\|");
    }

    private static void line(StringBuilder out, String text) {
        out.append(text).append('\n');
    }
}
