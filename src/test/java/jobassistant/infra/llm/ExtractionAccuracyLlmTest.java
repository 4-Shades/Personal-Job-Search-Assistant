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
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import jobassistant.testfixtures.labeled.ExtractionScore;
import jobassistant.testfixtures.labeled.LabeledJob;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Measures how well and how fast the local model extracts requirements from the
 * labeled sample, before and after the deterministic post-processing (grounding
 * check, text fields, technology dictionary). It began as the extraction spike of
 * phase 3, which reported only; since phase 20 it fails when a target is missed.
 *
 * <p>Run with {@code mvnw test -Pllm}. Options: {@code -Dollama.model=qwen2.5:3b},
 * {@code -Dprompt.version=v0}, {@code -Dollama.baseUrl=...},
 * {@code -Djobs.dir=path/to/real/sample}. The report and the raw model output go
 * to {@code target/extraction-accuracy/}.
 */
@Tag("llm")
@Tag("SRS-73")
@Tag("SRS-76")
@Tag("V10")
@DisplayName("Extraction accuracy and time")
class ExtractionAccuracyLlmTest {

    /** "Retry up to two times" (SRS-23, assumption A3): 3 attempts in total. */
    private static final int MAX_ATTEMPTS = 3;

    /** SRS-76 target. */
    private static final double TARGET_RECALL = 0.90;

    /** SRS-73 target per extraction. */
    private static final Duration TARGET_TIME = Duration.ofSeconds(60);

    private record JobResult(String id, int attempts, boolean firstAttemptValid, boolean valid,
            Duration firstCall, Duration total, ExtractionScore raw, ExtractionScore processed,
            List<String> dropped, List<String> moved, List<String> lastProblems, String lastRawOutput) {
    }

    @Test
    @DisplayName("at least 90% of required skills are found, and each description takes at most 60 s")
    void measure() throws IOException {
        OllamaSettings settings = OllamaSettings.fromSystemProperties();
        ExtractionPrompt prompt = ExtractionPrompt.load(System.getProperty("prompt.version", ExtractionPrompt.VERSION));
        String digest = modelDigest(settings);
        List<LabeledJob> sample = LabeledJob.loadSample();
        assertThat(sample).as("labeled sample").isNotEmpty();

        RequirementExtractor extractor = RequirementExtractor.forOllama(settings, prompt);
        ExtractionPostProcessor postProcessor = new ExtractionPostProcessor(TechnologyDictionary.load());

        // The first call loads the model into memory. Time it separately.
        Duration warmUp = extractor.extract(sample.getFirst().description()).elapsed();

        List<JobResult> results = new ArrayList<>();
        for (LabeledJob job : sample) {
            results.add(run(extractor, postProcessor, job));
            System.out.printf("%s done%n", job.id());
        }

        String report = report(settings, digest, prompt.version(), sample.size(), warmUp, results);
        String slug = (settings.modelName() + "-" + prompt.version()).replaceAll("[^A-Za-z0-9.-]+", "_");
        Path out = Path.of("target", "extraction-accuracy", "report-" + slug + ".md");
        Path rawDir = out.resolveSibling("raw-" + slug);
        Files.createDirectories(rawDir);
        Files.writeString(out, report, StandardCharsets.UTF_8);
        for (JobResult r : results) {
            Files.writeString(rawDir.resolve(r.id() + ".json"),
                    r.lastRawOutput() == null ? "" : r.lastRawOutput(), StandardCharsets.UTF_8);
        }
        System.out.println(report);
        System.out.println("Report written to " + out.toAbsolutePath());

        assertThat(results).allSatisfy(result -> assertThat(result.total()).isLessThanOrEqualTo(TARGET_TIME));
        assertThat(recall(results, JobResult::processed)).as("required skill recall").isGreaterThanOrEqualTo(TARGET_RECALL);
    }

    private static JobResult run(RequirementExtractor extractor, ExtractionPostProcessor postProcessor,
            LabeledJob job) {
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
        if (attempt.requirements().isEmpty()) {
            ExtractionScore failed = ExtractionScore.failed(job.labels());
            return new JobResult(job.id(), attempts, firstValid, false, first, total, failed, failed,
                    List.of(), List.of(), attempt.problems(), attempt.rawOutput());
        }
        ExtractedJobRequirements raw = attempt.requirements().get();
        ExtractionPostProcessor.Result processed = postProcessor.process(job.description(), raw);
        return new JobResult(job.id(), attempts, firstValid, true, first, total,
                ExtractionScore.of(job.labels(), raw),
                ExtractionScore.of(job.labels(), processed.requirements()),
                processed.dropped(), processed.moved(), attempt.problems(), attempt.rawOutput());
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
        int n = results.size();
        List<Duration> firstCalls = results.stream().map(JobResult::firstCall).sorted().toList();
        Duration mean = firstCalls.stream().reduce(Duration.ZERO, Duration::plus).dividedBy(firstCalls.size());
        Duration median = firstCalls.get(firstCalls.size() / 2);
        Duration max = firstCalls.getLast();
        Duration slowestTotal = results.stream().map(JobResult::total).max(Comparator.naturalOrder()).orElseThrow();
        int dropped = sum(results, r -> r.dropped().size());
        int moved = sum(results, r -> r.moved().size());

        var out = new StringBuilder();
        line(out, "# Extraction accuracy report");
        line(out, "");
        line(out, "| | |");
        line(out, "|---|---|");
        line(out, "| Run | " + LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).substring(0, 19) + " |");
        line(out, "| Model | `" + settings.modelName() + "` |");
        line(out, "| Model digest | `" + digest + "` |");
        line(out, "| Prompt | " + promptVersion + " |");
        line(out, "| Settings | temperature " + settings.temperature() + ", seed " + settings.seed()
                + ", context " + settings.contextWindow() + " |");
        line(out, "| Sample | " + sampleSize + " descriptions from `"
                + System.getProperty("jobs.dir", LabeledJob.DEFAULT_RESOURCE) + "` |");
        line(out, "");
        line(out, "## Summary");
        line(out, "");
        line(out, "| Measure | Model output | After post-processing | Target |");
        line(out, "|---|---|---|---|");
        double rawRecall = recall(results, JobResult::raw);
        double processedRecall = recall(results, JobResult::processed);
        line(out, "| **Required skill recall (SRS-76)** | **" + pct(rawRecall) + "** | **" + pct(processedRecall)
                + "** | " + pct(TARGET_RECALL) + (processedRecall >= TARGET_RECALL ? " met" : " not met") + " |");
        row(out, "Required recall in the right list", results, s -> pct(ratio(s, ExtractionScore::requiredFoundStrict,
                ExtractionScore::requiredLabels)));
        row(out, "Required items extracted only as preferred", results,
                s -> String.valueOf(sumScores(s, ExtractionScore::requiredFoundOnlyAsPreferred)));
        row(out, "Required items matching no label", results, s -> sumScores(s, x -> x.extras().size()) + " of "
                + (sumScores(s, ExtractionScore::requiredFound) + sumScores(s, x -> x.extras().size())));
        row(out, "Preferred recall", results, s -> pct(ratio(s, ExtractionScore::preferredFound,
                ExtractionScore::preferredLabels)));
        row(out, "Required qualification recall", results, s -> pct(ratio(s, ExtractionScore::qualificationsFound,
                ExtractionScore::qualificationLabels)));
        row(out, "Minimum years correct", results, s -> countScores(s, ExtractionScore::yearsCorrect) + " of " + n);
        row(out, "Work arrangement correct", results,
                s -> countScores(s, ExtractionScore::arrangementCorrect) + " of " + n);
        row(out, "Deadline correct", results, s -> countScores(s, ExtractionScore::deadlineCorrect) + " of " + n);
        line(out, "| Items dropped as not in the description | | " + dropped + " | |");
        line(out, "| Items moved from skills to technologies | | " + moved + " | |");
        line(out, "| Valid on first attempt | " + count(results, JobResult::firstAttemptValid) + " of " + n + " | | |");
        line(out, "| Valid within " + MAX_ATTEMPTS + " attempts | " + count(results, JobResult::valid) + " of " + n
                + " | | |");
        line(out, "| Time per extraction (first attempt) | mean " + secs(mean) + ", median " + secs(median)
                + ", max " + secs(max) + " | | " + secs(TARGET_TIME)
                + (max.compareTo(TARGET_TIME) <= 0 ? " met" : " not met") + " |");
        line(out, "| Slowest job including retries | " + secs(slowestTotal) + " | | |");
        line(out, "| Warm-up call (loads the model) | " + secs(warmUp) + " | | |");
        line(out, "");
        line(out, "## Per description, after post-processing");
        line(out, "");
        line(out, "| Job | Recall | Strict | Pref | Years | Arr. | Deadline | Time | Missed required | Extras | Dropped |");
        line(out, "|---|---|---|---|---|---|---|---|---|---|---|");
        for (JobResult r : results) {
            ExtractionScore s = r.processed();
            line(out, "| " + r.id()
                    + " | " + s.requiredFound() + "/" + s.requiredLabels()
                    + " | " + s.requiredFoundStrict() + "/" + s.requiredLabels()
                    + " | " + s.preferredFound() + "/" + s.preferredLabels()
                    + " | " + mark(s.yearsCorrect())
                    + " | " + mark(s.arrangementCorrect())
                    + " | " + mark(s.deadlineCorrect())
                    + " | " + secs(r.total()) + (r.attempts() > 1 ? " (" + r.attempts() + " tries)" : "")
                    + " | " + escape(String.join(", ", s.missedRequired()))
                    + " | " + escape(String.join(", ", s.extras()))
                    + " | " + escape(String.join(", ", r.dropped())) + " |");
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

    private static void row(StringBuilder out, String label, List<JobResult> results,
            Function<List<ExtractionScore>, String> measure) {
        List<ExtractionScore> raw = results.stream().map(JobResult::raw).toList();
        List<ExtractionScore> processed = results.stream().map(JobResult::processed).toList();
        line(out, "| " + label + " | " + measure.apply(raw) + " | " + measure.apply(processed) + " | |");
    }

    private static double recall(List<JobResult> results, Function<JobResult, ExtractionScore> which) {
        List<ExtractionScore> scores = results.stream().map(which).toList();
        return ratio(scores, ExtractionScore::requiredFound, ExtractionScore::requiredLabels);
    }

    private static double ratio(List<ExtractionScore> scores, ToIntFunction<ExtractionScore> part,
            ToIntFunction<ExtractionScore> whole) {
        int w = sumScores(scores, whole);
        return w == 0 ? 0 : (double) sumScores(scores, part) / w;
    }

    private static int sumScores(List<ExtractionScore> scores, ToIntFunction<ExtractionScore> f) {
        return scores.stream().mapToInt(f).sum();
    }

    private static int countScores(List<ExtractionScore> scores, Predicate<ExtractionScore> f) {
        return (int) scores.stream().filter(f).count();
    }

    private static int sum(List<JobResult> results, ToIntFunction<JobResult> f) {
        return results.stream().mapToInt(f).sum();
    }

    private static int count(List<JobResult> results, Predicate<JobResult> f) {
        return (int) results.stream().filter(f).count();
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
