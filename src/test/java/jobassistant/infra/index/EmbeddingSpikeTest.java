package jobassistant.infra.index;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.allminilml6v2q.AllMiniLmL6V2QuantizedEmbeddingModel;
import dev.langchain4j.model.embedding.onnx.bgesmallenv15q.BgeSmallEnV15QuantizedEmbeddingModel;
import dev.langchain4j.model.ollama.OllamaEmbeddingModel;
import dev.langchain4j.store.embedding.CosineSimilarity;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import jobassistant.infra.llm.OllamaSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Phase 3 embedding spike: compares in-process embedding models with an Ollama
 * one on retrieval quality and speed (SRS 4.3 open question), and proposes the
 * Strong / Partial / Missing thresholds (assumption A6).
 *
 * <p>Run with {@code mvnw test -Pllm -Dtest=EmbeddingSpikeTest}. Needs Ollama with
 * {@code embeddinggemma} for the Ollama row. The report goes to
 * {@code target/embedding-spike/report.md}.
 */
@Tag("llm")
@DisplayName("Embedding spike")
class EmbeddingSpikeTest {

    record Evidence(String id, String type, String text) {
    }

    record Requirement(String text, List<String> strong, List<String> partial) {

        Strength truth() {
            return !strong.isEmpty() ? Strength.STRONG : !partial.isEmpty() ? Strength.PARTIAL : Strength.MISSING;
        }
    }

    record Sample(String _note, List<Evidence> evidence, List<Requirement> requirements) {
    }

    enum Strength { STRONG, PARTIAL, MISSING }

    private record Candidate(String name, String where, Supplier<EmbeddingModel> factory) {
    }

    private record Thresholds(double strong, double partial, int correct, int overclaims) {
    }

    private record ModelResult(String name, String where, Duration load, Duration perItem, int top1Relevant,
            int withRelevant, int strongInTop3, int strongTotal, List<Double> best, Thresholds thresholds,
            double strongMean, double partialMean, double missingMean, String error) {
    }

    @Test
    @DisplayName("compares embedding models and proposes match-strength thresholds")
    void compare() throws IOException {
        Sample sample;
        try (InputStream in = getClass().getResourceAsStream("/evidence/retrieval-sample.json")) {
            sample = new ObjectMapper().readValue(in, Sample.class);
        }
        String ollamaUrl = OllamaSettings.fromSystemProperties().baseUrl();
        List<Candidate> candidates = List.of(
                new Candidate("all-MiniLM-L6-v2 (quantized)", "in-process", AllMiniLmL6V2QuantizedEmbeddingModel::new),
                new Candidate("bge-small-en-v1.5 (quantized)", "in-process", BgeSmallEnV15QuantizedEmbeddingModel::new),
                new Candidate("embeddinggemma", "Ollama", () -> OllamaEmbeddingModel.builder()
                        .baseUrl(ollamaUrl).modelName("embeddinggemma").timeout(Duration.ofSeconds(120)).build()));

        List<ModelResult> results = new ArrayList<>();
        for (Candidate c : candidates) {
            results.add(evaluate(c, sample));
            System.out.println(c.name() + " done");
        }

        String report = report(sample, results);
        Path out = Path.of("target", "embedding-spike", "report.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, report, StandardCharsets.UTF_8);
        System.out.println(report);
        System.out.println("Report written to " + out.toAbsolutePath());

        assertThat(results).hasSize(candidates.size());
    }

    private static ModelResult evaluate(Candidate candidate, Sample sample) {
        try {
            long t0 = System.nanoTime();
            EmbeddingModel model = candidate.factory().get();
            model.embed("warm up");
            Duration load = Duration.ofNanos(System.nanoTime() - t0);

            long t1 = System.nanoTime();
            List<Embedding> evidence = model.embedAll(sample.evidence().stream()
                    .map(e -> TextSegment.from(e.text())).toList()).content();
            List<Embedding> queries = new ArrayList<>();
            for (Requirement r : sample.requirements()) {
                queries.add(model.embed(r.text()).content());
            }
            int items = sample.evidence().size() + sample.requirements().size();
            Duration perItem = Duration.ofNanos(System.nanoTime() - t1).dividedBy(items);

            int top1Relevant = 0;
            int withRelevant = 0;
            int strongInTop3 = 0;
            int strongTotal = 0;
            List<Double> best = new ArrayList<>();
            List<Double> strongSims = new ArrayList<>();
            List<Double> partialSims = new ArrayList<>();
            List<Double> missingSims = new ArrayList<>();
            for (int q = 0; q < sample.requirements().size(); q++) {
                Requirement r = sample.requirements().get(q);
                List<Integer> ranked = new ArrayList<>();
                double[] sims = new double[evidence.size()];
                for (int e = 0; e < evidence.size(); e++) {
                    sims[e] = CosineSimilarity.between(queries.get(q), evidence.get(e));
                    ranked.add(e);
                }
                ranked.sort(Comparator.comparingDouble((Integer e) -> sims[e]).reversed());
                double top = sims[ranked.getFirst()];
                best.add(top);
                switch (r.truth()) {
                    case STRONG -> strongSims.add(top);
                    case PARTIAL -> partialSims.add(top);
                    case MISSING -> missingSims.add(top);
                }
                Set<String> relevant = new java.util.HashSet<>(r.strong());
                relevant.addAll(r.partial());
                if (!relevant.isEmpty()) {
                    withRelevant++;
                    if (relevant.contains(sample.evidence().get(ranked.getFirst()).id())) {
                        top1Relevant++;
                    }
                }
                for (String id : r.strong()) {
                    strongTotal++;
                    for (int k = 0; k < Math.min(3, ranked.size()); k++) {
                        if (sample.evidence().get(ranked.get(k)).id().equals(id)) {
                            strongInTop3++;
                        }
                    }
                }
            }
            Thresholds thresholds = bestThresholds(sample.requirements(), best);
            return new ModelResult(candidate.name(), candidate.where(), load, perItem, top1Relevant, withRelevant,
                    strongInTop3, strongTotal, best, thresholds, mean(strongSims), mean(partialSims),
                    mean(missingSims), null);
        } catch (RuntimeException e) {
            return new ModelResult(candidate.name(), candidate.where(), Duration.ZERO, Duration.ZERO, 0, 0, 0, 0,
                    List.of(), null, 0, 0, 0, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /**
     * Grid search for the thresholds that label the most requirements correctly
     * from their best similarity. Ties go to fewer overclaims (Missing or Partial
     * shown as Strong), then to the stricter thresholds.
     */
    private static Thresholds bestThresholds(List<Requirement> requirements, List<Double> best) {
        Thresholds winner = null;
        for (int s = 100; s >= 0; s--) {
            for (int p = s; p >= 0; p--) {
                double strong = s / 100.0;
                double partial = p / 100.0;
                int correct = 0;
                int overclaims = 0;
                for (int i = 0; i < requirements.size(); i++) {
                    Strength predicted = classify(best.get(i), strong, partial);
                    Strength truth = requirements.get(i).truth();
                    if (predicted == truth) {
                        correct++;
                    } else if (predicted.ordinal() < truth.ordinal()) {
                        overclaims++;
                    }
                }
                if (winner == null || correct > winner.correct()
                        || (correct == winner.correct() && overclaims < winner.overclaims())) {
                    winner = new Thresholds(strong, partial, correct, overclaims);
                }
            }
        }
        return winner;
    }

    private static Strength classify(double similarity, double strong, double partial) {
        return similarity >= strong ? Strength.STRONG : similarity >= partial ? Strength.PARTIAL : Strength.MISSING;
    }

    private static double mean(List<Double> values) {
        return values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }

    private static String report(Sample sample, List<ModelResult> results) {
        var out = new StringBuilder();
        out.append("# Embedding spike report\n\n");
        out.append("Sample: ").append(sample.evidence().size()).append(" evidence items, ")
                .append(sample.requirements().size()).append(" requirements (")
                .append(sample.requirements().stream().filter(r -> r.truth() == Strength.STRONG).count()).append(" Strong, ")
                .append(sample.requirements().stream().filter(r -> r.truth() == Strength.PARTIAL).count()).append(" Partial, ")
                .append(sample.requirements().stream().filter(r -> r.truth() == Strength.MISSING).count())
                .append(" Missing). Similarity is cosine; each requirement takes its best-matching evidence item.\n\n");
        out.append("| Model | Runs | Load | Per item | Top-1 relevant | Strong in top 3 | Mean best similarity (Strong / Partial / Missing) | Best thresholds (Strong / Partial) | Labeled correctly | Overclaims |\n");
        out.append("|---|---|---|---|---|---|---|---|---|---|\n");
        for (ModelResult r : results) {
            if (r.error() != null) {
                out.append("| ").append(r.name()).append(" | ").append(r.where()).append(" | failed: ")
                        .append(r.error().replace("|", "\\|")).append(" | | | | | | | |\n");
                continue;
            }
            out.append("| ").append(r.name())
                    .append(" | ").append(r.where())
                    .append(" | ").append(ms(r.load()))
                    .append(" | ").append(ms(r.perItem()))
                    .append(" | ").append(r.top1Relevant()).append(" of ").append(r.withRelevant())
                    .append(" | ").append(r.strongInTop3()).append(" of ").append(r.strongTotal())
                    .append(" | ").append(f(r.strongMean())).append(" / ").append(f(r.partialMean())).append(" / ")
                    .append(f(r.missingMean()))
                    .append(" | ").append(f(r.thresholds().strong())).append(" / ").append(f(r.thresholds().partial()))
                    .append(" | ").append(r.thresholds().correct()).append(" of ").append(sample.requirements().size())
                    .append(" | ").append(r.thresholds().overclaims())
                    .append(" |\n");
        }
        out.append("\n## Best similarity per requirement\n\n| Requirement | Expected |");
        for (ModelResult r : results) {
            out.append(" ").append(r.name()).append(" |");
        }
        out.append("\n|---|---|");
        results.forEach(r -> out.append("---|"));
        out.append("\n");
        for (int i = 0; i < sample.requirements().size(); i++) {
            Requirement q = sample.requirements().get(i);
            out.append("| ").append(q.text()).append(" | ").append(q.truth());
            for (ModelResult r : results) {
                if (r.error() != null) {
                    out.append(" | n/a");
                } else {
                    double s = r.best().get(i);
                    Strength predicted = classify(s, r.thresholds().strong(), r.thresholds().partial());
                    out.append(" | ").append(f(s)).append(predicted == q.truth() ? "" : " (" + predicted + ")");
                }
            }
            out.append(" |\n");
        }
        return out.toString();
    }

    private static String f(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String ms(Duration d) {
        return d.toMillis() + " ms";
    }
}
