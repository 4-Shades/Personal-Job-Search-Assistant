package jobassistant.app.document;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import jobassistant.app.port.DocumentExporter;
import jobassistant.domain.document.DocumentVersion;

/**
 * Writes a saved version to a file the user chose (SRS-42). The claims are checked against the
 * evidence of this moment first, and nothing is written while one is not supported (SRS-39).
 */
public final class ExportDocument {

    private final ManageDocuments documents;
    private final DocumentExporter exporter;

    public ExportDocument(ManageDocuments documents, DocumentExporter exporter) {
        this.documents = Objects.requireNonNull(documents, "documents");
        this.exporter = Objects.requireNonNull(exporter, "exporter");
    }

    /**
     * @throws jobassistant.domain.document.UnsupportedClaimsException if a claim or field is not supported
     * @throws UncheckedIOException if the file could not be written; an existing file is then unchanged
     */
    public void export(DocumentVersion version, Path target) {
        Objects.requireNonNull(target, "target");
        write(content(version), target);
    }

    /**
     * The file's bytes, after the same check.
     *
     * @throws jobassistant.domain.document.UnsupportedClaimsException if a claim or field is not supported
     */
    public byte[] content(DocumentVersion version) {
        return exporter.export(documents.exportableLines(version));
    }

    /** @throws UncheckedIOException if the file could not be written; an existing file is then unchanged */
    public static void write(byte[] content, Path target) {
        try {
            // Written beside the target first, so a failure never leaves half a document.
            Path partial = Files.createTempFile(target.toAbsolutePath().getParent(), "export", ".tmp");
            try {
                Files.write(partial, content);
                Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(partial);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
