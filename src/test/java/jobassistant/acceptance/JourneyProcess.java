package jobassistant.acceptance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.TreeSet;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

/**
 * Runs {@link M1Journey} in a process of its own and prints {@code SENT host:port} for every address
 * the process wrote to, as the Java runtime itself recorded it. Arguments: root, Ollama, feed.
 */
final class JourneyProcess {

    private JourneyProcess() {
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        Set<String> sent = new TreeSet<>();
        try (Recording recording = new Recording()) {
            recording.enable("jdk.SocketWrite").withThreshold(Duration.ZERO).withoutStackTrace();
            recording.start();
            new M1Journey(root, args[1]).prepare().run(args.length > 2 ? args[2] : null);
            recording.stop();
            Path file = root.resolve("sockets.jfr");
            recording.dump(file);
            for (RecordedEvent event : RecordingFile.readAllEvents(file)) {
                // Port 0 is a socket file on this disk, which the runtime uses to wake its own threads.
                if (event.getInt("port") != 0) {
                    sent.add(event.getString("address") + ":" + event.getInt("port"));
                }
            }
            Files.delete(file);
        }
        sent.forEach(address -> System.out.println("SENT " + address));
        AppProcess.readyAndWait();
    }
}
