package jobassistant.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import jobassistant.Launcher;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.port.VaultInUseException;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;
import jobassistant.domain.source.SourceKind;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.FileSkipNotices;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The application itself, started with {@code --headless} in a process of its own, against a real vault (V12). */
@Tag("integration")
@Tag("SRS-62")
@Tag("SRS-63")
@Tag("V12")
@DisplayName("A headless run in its own process")
class HeadlessRunIT {

    @TempDir
    Path root;

    private final CountDownLatch asked = new CountDownLatch(1);
    private final CountDownLatch answer = new CountDownLatch(1);
    private final AtomicInteger requests = new AtomicInteger();
    private HttpServer feed;
    private Path data;

    @BeforeEach
    void vaultWithDueDiscovery() throws Exception {
        byte[] page = getClass().getResourceAsStream("/feeds/example-rss.xml").readAllBytes();
        feed = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        feed.createContext("/", exchange -> {
            requests.incrementAndGet();
            asked.countDown();
            try {
                answer.await(1, TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.getResponseHeaders().add("Content-Type", "application/rss+xml");
            exchange.sendResponseHeaders(200, page.length);
            try (var out = exchange.getResponseBody()) {
                out.write(page);
            }
        });
        feed.start();
        data = root.resolve("data");
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                session.sources().save(new JobSourceEntry(SourceId.random(), "Example RSS", SourceKind.RSS,
                        URI.create("http://127.0.0.1:" + feed.getAddress().getPort() + "/jobs.rss"), true,
                        Duration.ofSeconds(1)));
                session.settings().saveSchedule(Workflow.DISCOVERY, new Schedule(true, Duration.ofHours(6)));
            });
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        Files.createDirectories(root.resolve("work"));
    }

    @AfterEach
    void stopFeed() {
        answer.countDown();
        feed.stop(0);
    }

    private Path output() {
        return root.resolve("work").resolve("output.txt");
    }

    private Process headless(String input) throws Exception {
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--enable-native-access=ALL-UNNAMED", "-Xmx512m", "-Xlog:class+load:file=classes.log",
                "-Duser.home=" + root.resolve("work"), "-Djava.io.tmpdir=" + root.resolve("work"),
                "-D" + PropertiesAppConfigStore.CONFIG_DIR_PROPERTY + "=" + root.resolve("config"),
                "-cp", System.getProperty("java.class.path"), Launcher.class.getName(), "--headless")
                .directory(root.resolve("work").toFile()).redirectErrorStream(true)
                .redirectOutput(output().toFile()).start();
        try (var in = process.getOutputStream()) {
            in.write(input.getBytes(StandardCharsets.UTF_8));
        }
        return process;
    }

    private int exitCode(Process process) throws Exception {
        try {
            assertThat(process.waitFor(1, TimeUnit.MINUTES)).as("it ends by itself").isTrue();
            return process.exitValue();
        } finally {
            process.destroyForcibly();
        }
    }

    private VaultSession open() {
        return new H2Vaults(VaultFixture.settings()).open(data, VaultFixture.PASSPHRASE.toCharArray());
    }

    @Test
    @Tag("SRS-65")
    @Tag("SRS-84")
    @Tag("SRS-87")
    @Tag("V8")
    @DisplayName("it runs due discovery without JavaFX or an open port, keeps others out meanwhile, and ends with code 0")
    void runs() throws Exception {
        Process running = headless(VaultFixture.PASSPHRASE + "\n");
        try {
            assertThat(asked.await(1, TimeUnit.MINUTES)).as("discovery started").isTrue();
            assertThat(AppProcess.openPorts(running.pid())).isEmpty();
            assertThatThrownBy(this::open).isInstanceOf(VaultInUseException.class);
        } finally {
            answer.countDown();
        }

        assertThat(exitCode(running)).as(Files.readString(output())).isZero();
        assertThat(Files.readString(output()).strip()).endsWith("Job discovery: done.")
                .doesNotContain(VaultFixture.PASSPHRASE);
        assertThat(Files.readString(root.resolve("work").resolve("classes.log")))
                .contains("jobassistant.headless.HeadlessApp").doesNotContain(" javafx.");
        assertThat(exitCode(headless(VaultFixture.PASSPHRASE))).isZero();
        assertThat(Files.readString(output())).contains("Nothing was due.");
        assertThat(requests).hasValue(1);
        try (VaultSession session = open()) {
            assertThat(session.transactions().inTransaction(session.jobs()::findAll)).hasSize(2);
            assertThat(session.transactions().inTransaction(() -> session.workflowRuns().latest(10)))
                    .singleElement().matches(run -> run.startedBy() == StartedBy.SCHEDULE && !run.hasFailed());
        }
    }

    @Test
    @DisplayName("while the application has the vault open, it writes nothing there, asks no source and leaves a notice")
    void skipped() throws Exception {
        try (VaultSession session = open()) {
            assertThat(exitCode(headless(VaultFixture.PASSPHRASE))).as(Files.readString(output())).isZero();

            assertThat(Files.readString(output())).contains("Skipped: the application is already open.");
            assertThat(new FileSkipNotices().take(data)).extracting(SkipNotice::reason)
                    .containsExactly(SkipNotice.Reason.ALREADY_OPEN);
            assertThat(session.transactions().inTransaction(() -> session.workflowRuns().latest(10))).isEmpty();
            assertThat(session.transactions().inTransaction(session.jobs()::findAll)).isEmpty();
        }
        assertThat(requests).hasValue(0);
    }

    @Test
    @Tag("SRS-58")
    @DisplayName("without a passphrase it does not wait for one, and says so")
    void noPassphrase() throws Exception {
        assertThat(exitCode(headless(""))).isEqualTo(2);

        assertThat(Files.readString(output())).contains("the passphrase is missing or wrong");
        assertThat(new FileSkipNotices().take(data)).extracting(SkipNotice::reason)
                .isEqualTo(List.of(SkipNotice.Reason.NOT_UNLOCKED));
        assertThat(requests).hasValue(0);
    }
}
