package jobassistant.ui.document;

import java.util.Objects;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;

/** An evidence item in a list, with its source and status. */
public record EvidenceRow(EvidenceId id, String label) {

    public EvidenceRow {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(label, "label");
    }

    static EvidenceRow of(EvidenceItem item) {
        return new EvidenceRow(item.id(), item.text().replaceAll("\\s+", " ") + " (" + item.source().display() + ", "
                + (item.isVerified() ? "Verified" : "Inferred") + ")");
    }

    /** What the list shows. */
    @Override
    public String toString() {
        return label;
    }
}
