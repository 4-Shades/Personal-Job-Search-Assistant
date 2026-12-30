package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import jobassistant.app.document.GenerationOutcome;
import jobassistant.app.port.DraftWriter;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.domain.document.DocumentOutline;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.Job;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.testfixtures.labeled.LabeledJob;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Ten resumes and letters from the real model (V1). Its proposals and how many were rejected are
 * reported. {@code -Ddraft.jobs=2} tries a prompt on fewer jobs.
 */
@Tag("llm")
@Tag("SRS-34")
@Tag("SRS-35")
@Tag("SRS-36")
@Tag("V1")
@DisplayName("Claims in ten generated resumes")
class ClaimTraceabilityLlmTest {

    private final StringBuilder report = new StringBuilder("# Claims in generated documents\n");
    private final int[] proposed = new int[2];
    private int unusable;

    @Test
    @DisplayName("every claim in all ten resumes traces to Verified evidence")
    void everyClaimTraces() throws IOException, InterruptedException {
        OllamaSettings settings = OllamaSettings.fromSystemProperties();
        report.append("\nModel `").append(settings.modelName()).append("`, digest `").append(digest(settings))
                .append("`, prompts ").append(OllamaDraftWriter.VERSION).append(".\n");
        var sample = new DraftingSample(new Recorder(new OllamaDraftWriter()));
        int rejectedBullets = 0;
        int rejectedLetter = 0;
        int letters = 0;
        List<LabeledJob> jobs = LabeledJob.loadSample().stream().filter(job -> number(job) % 2 == 1)
                .limit(Integer.getInteger("draft.jobs", 10)).toList();
        for (LabeledJob labeled : jobs) {
            Job job = sample.save(labeled);
            report.append("\n## ").append(labeled.id()).append(' ').append(job.title().orElse("")).append('\n');
            var outcome = (GenerationOutcome.Generated) sample.generate.generate(job.id(), step -> { });
            rejectedBullets += outcome.rejectedBullets();
            rejectedLetter += outcome.rejectedLetter();
            assertSupported(sample, outcome.resume());
            if (outcome.letter().isPresent()) {
                letters++;
                assertSupported(sample, outcome.letter().get());
                report.append('\n').append(DocumentOutline.of(outcome.letter().get().body(),
                                ContactDetails.none()).stream()
                        .map(DocumentOutline.Line::text).collect(Collectors.joining("\n"))).append('\n');
            }
        }
        String summary = "\nJobs: " + jobs.size() + ", letters: " + letters + ". Bullets proposed: " + proposed[0]
                + ", rejected: " + rejectedBullets + ". Letter sentences proposed: " + proposed[1] + ", rejected: "
                + rejectedLetter + ". Unusable answers: " + unusable + ".\n";
        Path out = Path.of("target", "claim-traceability", "report.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, report.append(summary), StandardCharsets.UTF_8);
        System.out.println(summary);
        assertThat(letters).isEqualTo(jobs.size());
    }

    private static int number(LabeledJob job) {
        return Integer.parseInt(job.id().substring(3));
    }

    private static void assertSupported(DraftingSample sample, DocumentVersion version) {
        assertThat(sample.documents.review(version).checks()).isNotEmpty().allSatisfy(check -> {
            assertThat(check.problems()).as(check.claim().text()).isEmpty();
            assertThat(check.claim().evidence()).isNotEmpty().allSatisfy(id ->
                    assertThat(sample.vault.evidence().findById(id)).get().matches(EvidenceItem::isVerified));
        });
    }

    /** The model's build, so results of different runs can be compared. */
    static String digest(OllamaSettings settings) throws IOException, InterruptedException {
        HttpResponse<String> tags = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(settings.baseUrl() + "/api/tags")).build(),
                HttpResponse.BodyHandlers.ofString());
        for (JsonNode model : new ObjectMapper().readTree(tags.body()).path("models")) {
            if (model.path("name").asText().equals(settings.modelName())) {
                return model.path("digest").asText().substring(0, 12);
            }
        }
        return "unknown";
    }

    /** Writes every proposed bullet beside its evidence into the report. */
    private final class Recorder implements DraftWriter {

        private final DraftWriter writer;

        Recorder(DraftWriter writer) {
            this.writer = writer;
        }

        @Override
        public Reply bullets(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
            return record("bullet", 0, items, () -> writer.bullets(endpoint, items, attempt));
        }

        @Override
        public Reply letter(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
            return record("letter", 1, items, () -> writer.letter(endpoint, items, attempt));
        }

        private Reply record(String kind, int index, List<EvidenceItem> items, Supplier<Reply> call) {
            long start = System.nanoTime();
            Reply reply = call.get();
            report.append("\n").append(kind).append(": ").append((System.nanoTime() - start) / 1_000_000).append(" ms\n");
            if (reply instanceof Reply.Written written) {
                proposed[index] += written.sentences().size();
                written.sentences().forEach(sentence -> report.append("- ").append(kind).append(": ")
                        .append(sentence.text()).append("\n  - from: ").append(texts(items, sentence)).append('\n'));
            } else {
                unusable++;
            }
            return reply;
        }

        private static String texts(List<EvidenceItem> items, Sentence sentence) {
            return items.stream().filter(item -> sentence.evidence().contains(item.id())).map(EvidenceItem::text)
                    .collect(Collectors.joining(" | "));
        }
    }
}
