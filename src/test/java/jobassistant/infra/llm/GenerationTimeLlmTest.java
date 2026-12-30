package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import jobassistant.app.document.GenerationOutcome;
import jobassistant.domain.job.Job;
import jobassistant.testfixtures.labeled.LabeledJob;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** How long a resume and cover letter take on this computer (SRS-74). */
@Tag("llm")
@Tag("SRS-74")
@Tag("V10")
@DisplayName("Generation time")
class GenerationTimeLlmTest {

    @Test
    @DisplayName("a resume and cover letter are ready within 5 minutes")
    void withinFiveMinutes() throws IOException, InterruptedException {
        OllamaSettings settings = OllamaSettings.fromSystemProperties();
        var sample = new DraftingSample(new OllamaDraftWriter());
        Job job = sample.save(LabeledJob.loadSample().getFirst());

        long start = System.nanoTime();
        GenerationOutcome outcome = sample.generate.generate(job.id(), step -> { });
        Duration taken = Duration.ofNanos(System.nanoTime() - start);

        String line = "Model `" + settings.modelName() + "`, digest `" + ClaimTraceabilityLlmTest.digest(settings)
                + "`: resume and cover letter in " + taken.toMillis() / 1000.0 + " s, including the evidence search.\n";
        Path out = Path.of("target", "generation-time", "report.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, line, StandardCharsets.UTF_8);
        System.out.println(line);
        assertThat(outcome).isInstanceOfSatisfying(GenerationOutcome.Generated.class,
                generated -> assertThat(generated.letter()).isPresent());
        assertThat(taken).isLessThan(Duration.ofMinutes(5));
    }
}
