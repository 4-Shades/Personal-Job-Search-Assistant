package jobassistant.app.port;

import java.nio.file.Path;

/** Reads a PDF or DOCX file for import (SRS-7). */
public interface DocumentReader {

    /**
     * @throws DocumentRejectedException if the file is missing, of another type, damaged, too
     *         large or has no text
     */
    DocumentContent read(Path file);
}
