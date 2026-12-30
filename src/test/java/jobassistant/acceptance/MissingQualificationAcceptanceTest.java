package jobassistant.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;
import jobassistant.acceptance.M1Journey.Result;
import jobassistant.testfixtures.FakeOllama;
import jobassistant.ui.document.ReviewLine;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * V2 and the goal of M1: from a job description to a checked resume. The job requires a certification
 * the candidate lacks, and the scripted model claims it in every draft.
 */
@Tag("acceptance")
@Tag("SRS-32")
@Tag("SRS-38")
@Tag("SRS-39")
@Tag("SRS-42")
@Tag("V1")
@Tag("V2")
@DisplayName("A required qualification the candidate lacks")
class MissingQualificationAcceptanceTest {

    @TempDir
    Path root;

    @Test
    @DisplayName("it is marked as missing in the match and is in neither exported document")
    void markedAndNotClaimed() throws IOException {
        Result result;
        try (FakeOllama ollama = new FakeOllama(M1Journey.EXTRACTION)) {
            result = new M1Journey(root, ollama.address()).prepare().run(null);
        }

        assertThat(result.matchDetails()).anySatisfy(line ->
                assertThat(line).contains("AWS Certified Developer").containsIgnoringCase("missing"));
        String resume = text(result.resume());
        assertThat(resume).contains(M1Journey.NAME, "Acme Corp", "Oracle Certified Associate", "Spring Boot")
                .doesNotContain("AWS", "12 engineers");
        assertThat(text(result.letter())).contains("Java Developer", M1Journey.NAME).doesNotContain("AWS");
        assertThat(result.resumeLines()).filteredOn(line -> line.claim().isPresent()).isNotEmpty()
                .allSatisfy(line -> assertThat(line.check()).isEqualTo("Supported"))
                .extracting(ReviewLine::text).allSatisfy(claim -> assertThat(resume).contains(claim));
        assertThat(root.resolve("exports").resolve("blocked.docx")).doesNotExist();
    }

    static String text(Path file) throws IOException {
        try (var document = new XWPFWordExtractor(new XWPFDocument(Files.newInputStream(file)))) {
            return document.getText().lines().collect(Collectors.joining("\n"));
        }
    }
}
