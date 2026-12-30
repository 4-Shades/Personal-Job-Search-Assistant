package jobassistant.acceptance;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import jobassistant.infra.config.PropertiesAppConfigStore;

/**
 * Runs the application in a process of its own, so a test can look at it from outside: the ports it
 * opens, everything it prints, and every file it writes. Its working, home and temporary folders are
 * inside {@code root}, and what it prints goes to {@code root/output.txt}.
 */
final class AppProcess implements AutoCloseable {

    /** The child prints this when it is ready to be looked at, and then waits for a line of input. */
    static final String READY = "READY";

    private static final Duration LIMIT = Duration.ofMinutes(3);

    private final Process process;
    private final Path output;

    private AppProcess(Process process, Path output) {
        this.process = process;
        this.output = output;
    }

    /** Starts the class and returns when it is ready. */
    static AppProcess start(Path root, Class<?> main, String... arguments) throws IOException, InterruptedException {
        for (String folder : List.of("work", "home", "tmp", "config")) {
            Files.createDirectories(root.resolve(folder));
        }
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--enable-native-access=ALL-UNNAMED", "-Xmx512m",
                "-Duser.home=" + root.resolve("home"), "-Djava.io.tmpdir=" + root.resolve("tmp"),
                "-D" + PropertiesAppConfigStore.CONFIG_DIR_PROPERTY + "=" + root.resolve("config")));
        // Without a visible window, if these tests run without one.
        for (String display : List.of("glass.platform", "monocle.platform", "prism.order", "java.awt.headless")) {
            if (System.getProperty(display) != null) {
                command.add("-D" + display + "=" + System.getProperty(display));
            }
        }
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), main.getName(), root.toString()));
        command.addAll(List.of(arguments));
        Path output = root.resolve("output.txt");
        Process process = new ProcessBuilder(command).directory(root.resolve("work").toFile())
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        AppProcess app = new AppProcess(process, output);
        long started = System.nanoTime();
        while (!app.output().contains(READY)) {
            if (!process.isAlive() || System.nanoTime() - started > LIMIT.toNanos()) {
                app.close();
                throw new AssertionError("The application did not get ready:\n" + app.output());
            }
            Thread.sleep(100);
        }
        return app;
    }

    /** Called by the child: reports that it is ready, and keeps the process as it is until told to end. */
    static void readyAndWait() throws IOException {
        System.out.println(READY);
        System.in.read();
    }

    String output() throws IOException {
        return Files.readString(output, StandardCharsets.UTF_8);
    }

    /** The TCP ports it listens on and the UDP ports it is bound to, as the operating system lists them. */
    List<String> openPorts() throws IOException {
        return openPorts(process.pid());
    }

    static List<String> openPorts(long process) throws IOException {
        String pid = Long.toString(process);
        if (System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win")) {
            // "TCP 127.0.0.1:1234 0.0.0.0:0 LISTENING 42": the state is translated, the empty peer is not.
            return lines("netstat", "-ano").filter(line -> {
                String[] parts = line.strip().split("\\s+");
                return parts[parts.length - 1].equals(pid)
                        && (parts[0].equals("UDP") || parts[0].equals("TCP") && parts[2].endsWith(":0"));
            }).toList();
        }
        return lines("lsof", "-nP", "-a", "-p", pid, "-i")
                .filter(line -> line.contains("(LISTEN)") || line.contains("UDP")).toList();
    }

    private static Stream<String> lines(String... command) throws IOException {
        Process tool = new ProcessBuilder(command).redirectErrorStream(true).start();
        return new String(tool.getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines();
    }

    /** Lets it end by itself, so nothing is cut off, and stops it if it does not. */
    @Override
    public void close() {
        try {
            try (var input = process.getOutputStream()) {
                input.write('\n');
            } catch (IOException e) {
                // It has ended already.
            }
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroyForcibly().waitFor(20, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
        }
    }
}
