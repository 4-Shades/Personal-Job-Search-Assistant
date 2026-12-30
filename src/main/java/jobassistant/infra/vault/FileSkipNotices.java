package jobassistant.infra.vault;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.port.SkipNotices;

/** One line per notice in {@value #FILE} in the data folder: the time and the reason, and nothing else. */
public final class FileSkipNotices implements SkipNotices {

    public static final String FILE = "skipped-runs.txt";

    @Override
    public void leave(Path dataFolder, SkipNotice notice) {
        try {
            Files.writeString(dataFolder.resolve(FILE), notice.at() + " " + notice.reason() + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("The notice of the skipped run could not be written", e);
        }
    }

    @Override
    public List<SkipNotice> take(Path dataFolder) {
        Path file = dataFolder.resolve(FILE);
        if (!Files.exists(file)) {
            return List.of();
        }
        // Moved away first, so that a line written meanwhile goes to a new file.
        Path taken = dataFolder.resolve(FILE + ".read");
        try {
            Files.move(file, taken, StandardCopyOption.ATOMIC_MOVE);
            List<SkipNotice> notices = Files.readAllLines(taken).stream().flatMap(FileSkipNotices::read).toList();
            Files.delete(taken);
            return notices;
        } catch (IOException e) {
            return List.of(); // It is being written; the next look finds it.
        }
    }

    private static Stream<SkipNotice> read(String line) {
        String[] parts = line.strip().split(" ");
        try {
            return parts.length == 2 ? Stream.of(new SkipNotice(Instant.parse(parts[0]),
                    SkipNotice.Reason.valueOf(parts[1]))) : Stream.empty();
        } catch (DateTimeException | IllegalArgumentException e) {
            return Stream.empty(); // Not a line this application wrote.
        }
    }
}
