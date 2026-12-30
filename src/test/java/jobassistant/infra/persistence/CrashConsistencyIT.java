package jobassistant.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.job.Job;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * TDD.md section 7 and BDD.md "A forced exit leaves no partial records" (SRS-89). A child JVM
 * saves jobs, each with its requirements and a resume, and is killed with
 * {@link Process#destroyForcibly()}, so no shutdown hook runs.
 */
@Tag("integration")
@Tag("SRS-89")
@DisplayName("Crash consistency")
class CrashConsistencyIT {

    private static final long LINE_TIMEOUT_SECONDS = 60;

    @TempDir
    Path folder;

    @Test
    @DisplayName("a job saved in a transaction that never committed is absent after the kill")
    void uncommittedSaveIsAbsent() throws Exception {
        VaultFixture.create(folder).close();
        Child child = Child.start(folder, "pause");

        child.awaitLine("MIDDLE");
        // Give H2's background writer time to put the uncommitted pages in the file.
        Thread.sleep(1_500);
        child.kill();

        assertThat(reopenAndCheck()).isEmpty();
    }

    @RepeatedTest(value = 5, name = "kill {currentRepetition} of {totalRepetitions}")
    @DisplayName("jobs saved in a loop are each complete or absent, whenever the kill comes")
    void killDuringLoop(RepetitionInfo repetition) throws Exception {
        killDuringLoopOnce(repetition.getCurrentRepetition());
    }

    @RepeatedTest(value = 50, name = "kill {currentRepetition} of {totalRepetitions}")
    @Tag("slow")
    @DisplayName("many kills: jobs are each complete or absent")
    void killDuringLoopMany(RepetitionInfo repetition) throws Exception {
        killDuringLoopOnce(1_000 + repetition.getCurrentRepetition());
    }

    private void killDuringLoopOnce(long seed) throws Exception {
        VaultFixture.create(folder).close();
        Child child = Child.start(folder, "loop");
        child.awaitLine("COMMITTED 0");
        long delay = 50 + new Random(seed).nextInt(1_000);
        Thread.sleep(delay);
        child.kill();

        List<Job> jobs = reopenAndCheck();

        int reportedCommits = child.lastCommitted() + 1;
        assertThat(jobs.size())
                .as("seed %d, killed %d ms after the first commit: every reported commit survives", seed, delay)
                .isGreaterThanOrEqualTo(reportedCommits);
    }

    /** Opens the vault after the kill and checks that every job has all its requirements and its whole resume. */
    private List<Job> reopenAndCheck() {
        try (H2Vault vault = VaultFixture.open(folder)) {
            JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
            List<Job> jobs = transactions.inTransaction(new JdbcJobRepository(transactions)::findAll);
            assertThat(jobs).allSatisfy(job -> assertThat(job.requirements())
                    .as(job.title().orElse("untitled"))
                    .hasSize(CrashingWriter.REQUIREMENTS_PER_JOB));
            JdbcDocumentVersions versions = new JdbcDocumentVersions(transactions);
            for (Job job : jobs) {
                List<DocumentVersion> saved = transactions.inTransaction(() -> versions.findByJob(job.id()));
                assertThat(saved).hasSize(1);
                assertThat(saved.getFirst().body().claims()).hasSize(CrashingWriter.CLAIMS_PER_RESUME)
                        .allSatisfy(placed -> assertThat(placed.claim().evidence())
                                .hasSize(CrashingWriter.LINKS_PER_CLAIM));
            }
            return jobs;
        }
    }

    /** The child JVM, with its output read on a separate thread. */
    private record Child(Process process, BlockingQueue<String> lines, List<String> seen) {

        static Child start(Path folder, String mode) throws IOException {
            Path java = Path.of(System.getProperty("java.home"), "bin", "java");
            Process process = new ProcessBuilder(java.toString(),
                    "-cp", System.getProperty("java.class.path"),
                    CrashingWriter.class.getName(), folder.toString(), mode)
                    .redirectErrorStream(true)
                    .start();
            try (OutputStream in = process.getOutputStream()) {
                in.write((VaultFixture.PASSPHRASE + "\n").getBytes(StandardCharsets.UTF_8));
            }
            BlockingQueue<String> lines = new LinkedBlockingQueue<>();
            List<String> seen = Collections.synchronizedList(new ArrayList<>());
            Thread reader = new Thread(() -> {
                try (BufferedReader out = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    for (String line; (line = out.readLine()) != null; ) {
                        seen.add(line);
                        lines.add(line);
                    }
                } catch (IOException ignored) {
                    // The stream closes when the child is killed.
                }
            });
            reader.setDaemon(true);
            reader.start();
            return new Child(process, lines, seen);
        }

        void awaitLine(String expected) throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LINE_TIMEOUT_SECONDS);
            while (System.nanoTime() < deadline) {
                String line = lines.poll(1, TimeUnit.SECONDS);
                if (expected.equals(line)) {
                    return;
                }
                if (line == null && !process.isAlive()) {
                    break;
                }
            }
            kill();
            fail("The child did not print " + expected + ". Its output: " + String.join("\n", seen));
        }

        /** The highest n of the "COMMITTED n" lines read so far. */
        int lastCommitted() {
            synchronized (seen) {
                return seen.stream().filter(line -> line.startsWith("COMMITTED "))
                        .mapToInt(line -> Integer.parseInt(line.substring("COMMITTED ".length())))
                        .max().orElse(-1);
            }
        }

        void kill() throws InterruptedException {
            process.destroyForcibly();
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                fail("The child did not stop after being killed");
            }
        }
    }
}
