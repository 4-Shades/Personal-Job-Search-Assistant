package jobassistant.acceptance;

import static jobassistant.testfixtures.FileScan.filesContaining;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import jobassistant.testfixtures.FakeOllama;
import jobassistant.testfixtures.ImportFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * BDD.md section 12, "Logs contain no personal data". The application has no log file of its own, so
 * this looks at everything it prints and every file it writes, including those of its libraries. The
 * journey includes failures: a damaged import, an unusable model answer, and two refused exports.
 */
@Tag("integration")
@Tag("SRS-87")
@DisplayName("Personal data in logs")
class LogRedactionIT {

    @TempDir
    Path root;

    @Test
    @DisplayName("after import, analysis, generation and export, no output or file shows the candidate's data")
    void nothingReadable() throws Exception {
        try (FakeOllama ollama = new FakeOllama(M1Journey.EXTRACTION)) {
            AppProcess.start(root, JourneyProcess.class, ollama.address()).close();

            assertThat(ollama.requests().toString()).as("the data was used").contains(ImportFixtures.PHRASE);
        }
        M1Journey journey = new M1Journey(root, "");
        try (Stream<Path> exported = Files.list(journey.exports())) {
            assertThat(exported).hasSize(2);
        }
        // The files the user gave and asked for are not logs.
        Files.delete(ImportFixtures.resumePdf(journey.imports()));
        for (String secret : M1Journey.PRIVATE) {
            assertThat(filesContaining(root, secret)).as(secret).isEmpty();
        }
        assertThat(filesContaining(root, AppProcess.READY)).as("control: the output is searched")
                .containsExactly(root.resolve("output.txt"));
    }
}
