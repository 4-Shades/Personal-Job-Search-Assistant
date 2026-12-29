package jobassistant.app.port;

import java.util.Objects;

/**
 * A file read for import: its name, media type, original bytes (kept in the vault, SRS-79) and
 * extracted text with control characters removed (SRS-88).
 */
public record DocumentContent(String fileName, String mediaType, byte[] bytes, String text) {

    public DocumentContent {
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(mediaType, "mediaType");
        bytes = Objects.requireNonNull(bytes, "bytes").clone();
        Objects.requireNonNull(text, "text");
    }

    @Override
    public byte[] bytes() {
        return bytes.clone();
    }
}
