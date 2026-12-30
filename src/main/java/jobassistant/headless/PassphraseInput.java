package jobassistant.headless;

import java.io.Console;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Gets the passphrase for a run without a window: asked for in a terminal, otherwise the first line of
 * the standard input, in UTF-8. Never from the command line, which other programs can read.
 */
final class PassphraseInput {

    private static final int MOST_BYTES = 4_096;
    private static final char BYTE_ORDER_MARK = '\uFEFF';

    private PassphraseInput() {
    }

    /** Empty if none was given. The caller overwrites the array. */
    static char[] read(Console console, InputStream input) throws IOException {
        if (console != null && console.isTerminal()) {
            char[] typed = console.readPassword("Unlock passphrase: ");
            return typed == null ? new char[0] : typed;
        }
        return firstLine(input);
    }

    static char[] firstLine(InputStream input) throws IOException {
        byte[] bytes = new byte[MOST_BYTES];
        int length = 0;
        for (int next = input.read(); next != -1 && next != '\n' && length < MOST_BYTES; next = input.read()) {
            bytes[length++] = (byte) next;
        }
        if (length > 0 && bytes[length - 1] == '\r') {
            length--;
        }
        CharBuffer chars = StandardCharsets.UTF_8.decode(ByteBuffer.wrap(bytes, 0, length));
        // Windows PowerShell can put this mark in front of what it pipes.
        int from = chars.hasRemaining() && chars.get(0) == BYTE_ORDER_MARK ? 1 : 0;
        char[] passphrase = Arrays.copyOfRange(chars.array(), from, chars.limit());
        Arrays.fill(bytes, (byte) 0);
        Arrays.fill(chars.array(), '\0');
        return passphrase;
    }
}
