package jobassistant.app.port;

import java.util.List;
import jobassistant.domain.document.DocumentOutline;

/** Turns a document's lines into the bytes of a file (SRS-42). It decides only how lines look. */
@FunctionalInterface
public interface DocumentExporter {

    byte[] export(List<DocumentOutline.Line> lines);
}
