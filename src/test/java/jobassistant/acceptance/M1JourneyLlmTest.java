package jobassistant.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import jobassistant.acceptance.M1Journey.Result;
import jobassistant.infra.llm.OllamaSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The M1 acceptance run with the real model. The documents are kept in target/m1-journey for reading. */
@Tag("llm")
@Tag("V1")
@Tag("V2")
@DisplayName("M1 journey with the real model")
class M1JourneyLlmTest {

    @TempDir
    Path root;

    @Test
    @DisplayName("goes from a resume file and a job description to a checked resume and letter")
    void journey() throws IOException {
        long started = System.nanoTime();
        Result result = new M1Journey(root, OllamaSettings.fromSystemProperties().baseUrl()).prepare().run(null);
        Duration taken = Duration.ofNanos(System.nanoTime() - started);

        String resume = MissingQualificationAcceptanceTest.text(result.resume());
        String letter = MissingQualificationAcceptanceTest.text(result.letter());
        Path out = Files.createDirectories(Path.of("target", "m1-journey"));
        Files.copy(result.resume(), out.resolve("resume.docx"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.copy(result.letter(), out.resolve("letter.docx"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        String report = String.join("\n", List.of("Whole journey: " + taken.toSeconds() + " s", result.analysis(),
                "", "MATCH", String.join("\n", result.matchDetails()), "", "RESUME", resume, "", "LETTER", letter));
        Files.writeString(out.resolve("report.txt"), report, StandardCharsets.UTF_8);

        assertThat(resume).contains(M1Journey.NAME, "Acme Corp").doesNotContain("AWS");
        assertThat(letter).contains(M1Journey.NAME).doesNotContain("AWS");
    }
}
