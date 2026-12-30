package jobassistant.infra.desktop;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import jobassistant.Launcher;
import jobassistant.app.port.LoginStart;

/**
 * An entry in the user's own {@code Run} key, which Windows also lists under "Startup apps", so the
 * user can switch it off there too. It needs no administrator.
 *
 * <p>The installed application is started by its own program file. Without an installer, Java is started
 * with a file of arguments, because Windows allows only 260 characters here.
 */
public final class WindowsLoginStart implements LoginStart {

    static final String KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run";
    static final String NAME = "PersonalJobSearchAssistant";
    static final String ARGUMENTS_FILE = "start.args";

    /** Runs {@code reg.exe} and returns its exit code. */
    interface Registry {
        int run(List<String> arguments) throws IOException, InterruptedException;
    }

    private final boolean windows;
    private final String key;
    private final String program;
    private final Path argumentsFile;
    private final List<String> arguments;
    private final Registry registry;

    /** @param arguments what to start Java with; empty if {@code program} is the installed application */
    WindowsLoginStart(boolean windows, String key, String program, Path argumentsFile, List<String> arguments,
            Registry registry) {
        this.windows = windows;
        this.key = Objects.requireNonNull(key, "key");
        this.program = Objects.requireNonNull(program, "program");
        this.argumentsFile = Objects.requireNonNull(argumentsFile, "argumentsFile");
        this.arguments = List.copyOf(arguments);
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /** @param configFolder where the file of arguments goes; it holds paths of the program only */
    public static WindowsLoginStart production(Path configFolder) {
        return forKey(KEY, configFolder);
    }

    static WindowsLoginStart forKey(String key, Path configFolder) {
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        String installed = System.getProperty("jpackage.app-path");
        return new WindowsLoginStart(windows, key,
                installed != null ? installed : Path.of(System.getProperty("java.home"), "bin", "javaw.exe").toString(),
                configFolder.resolve(ARGUMENTS_FILE), installed != null ? List.of() : javaArguments(),
                WindowsLoginStart::reg);
    }

    private static List<String> javaArguments() {
        List<String> all = new ArrayList<>(ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                .filter(argument -> !argument.startsWith("-agentlib") && !argument.startsWith("-javaagent")).toList());
        String classPath = java.util.Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
                .map(entry -> Path.of(entry).toAbsolutePath().toString()).collect(Collectors.joining(File.pathSeparator));
        all.addAll(List.of("-cp", classPath, Launcher.class.getName()));
        return all;
    }

    private static int reg(List<String> arguments) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getenv("SystemRoot"), "System32", "reg.exe").toString());
        command.addAll(arguments);
        Process process = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IOException("reg.exe did not end");
        }
        return process.exitValue();
    }

    @Override
    public boolean supported() {
        return windows;
    }

    @Override
    public boolean enabled() {
        return windows && run(List.of("query", key, "/v", NAME)) == 0;
    }

    @Override
    public void enable(boolean on) {
        if (!windows) {
            throw new LoginStartException("Starting at login is available on Windows only", null);
        }
        if (!on) {
            if (enabled() && run(List.of("delete", key, "/v", NAME, "/f")) != 0) {
                throw new LoginStartException("Windows did not remove the application from its startup apps", null);
            }
            arguments(false);
            return;
        }
        arguments(!arguments.isEmpty());
        // Escaped for reg.exe, which takes the outer quotes off. In the registry both parts keep theirs.
        String command = "\\\"" + program + "\\\"" + (arguments.isEmpty() ? "" : " \\\"@" + argumentsFile + "\\\"");
        if (run(List.of("add", key, "/v", NAME, "/t", "REG_SZ", "/d", command, "/f")) != 0) {
            throw new LoginStartException("Windows did not add the application to its startup apps", null);
        }
    }

    private void arguments(boolean needed) {
        try {
            if (needed) {
                Files.createDirectories(argumentsFile.getParent());
                Files.write(argumentsFile, arguments.stream()
                        .map(argument -> '"' + argument.replace("\\", "\\\\").replace("\"", "\\\"") + '"').toList(),
                        Charset.forName(System.getProperty("native.encoding"))); // as the java launcher reads it
            } else {
                Files.deleteIfExists(argumentsFile);
            }
        } catch (IOException e) {
            throw new LoginStartException("The file " + argumentsFile + " could not be changed", e);
        }
    }

    private int run(List<String> command) {
        try {
            return registry.run(command);
        } catch (IOException e) {
            throw new LoginStartException("The Windows startup apps could not be read or changed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LoginStartException("The Windows startup apps could not be read or changed", e);
        }
    }
}
