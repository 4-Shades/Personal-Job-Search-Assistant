package jobassistant.testfixtures;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Looks for a phrase in the bytes of every file in a folder, as UTF-8 and UTF-16. */
public final class FileScan {

    private FileScan() {
    }

    public static List<Path> filesContaining(Path folder, String phrase) {
        List<byte[]> needles = List.of(
                phrase.getBytes(StandardCharsets.UTF_8),
                phrase.getBytes(StandardCharsets.UTF_16LE),
                phrase.getBytes(StandardCharsets.UTF_16BE));
        try (Stream<Path> files = Files.walk(folder)) {
            List<Path> found = new ArrayList<>();
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                byte[] bytes = Files.readAllBytes(file);
                if (needles.stream().anyMatch(needle -> indexOf(bytes, needle) >= 0)) {
                    found.add(file);
                }
            }
            return found;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int indexOf(byte[] bytes, byte[] needle) {
        outer:
        for (int i = 0; i <= bytes.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (bytes[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
