package jobassistant.testfixtures;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import jobassistant.app.port.DocumentContent;
import jobassistant.app.port.DocumentReader;
import jobassistant.app.port.DocumentRejectedException;

/** Returns the given text for any file, or refuses every file. */
public final class StubDocumentReader implements DocumentReader {

    private final String text;
    private final String refusal;

    private StubDocumentReader(String text, String refusal) {
        this.text = text;
        this.refusal = refusal;
    }

    public static StubDocumentReader withText(String text) {
        return new StubDocumentReader(text, null);
    }

    public static StubDocumentReader refusing(String reason) {
        return new StubDocumentReader(null, reason);
    }

    @Override
    public DocumentContent read(Path file) {
        if (refusal != null) {
            throw new DocumentRejectedException(refusal);
        }
        return new DocumentContent(file.getFileName().toString(), "application/pdf",
                text.getBytes(StandardCharsets.UTF_8), text);
    }
}
