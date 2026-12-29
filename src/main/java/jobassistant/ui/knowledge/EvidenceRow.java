package jobassistant.ui.knowledge;

import java.util.Objects;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;

/** One row of the knowledge base table: the item with its type, status and source as shown (SRS-9). */
public record EvidenceRow(EvidenceItem item, String type, String text, String status, String source) {

    public EvidenceRow {
        Objects.requireNonNull(item, "item");
    }

    public static EvidenceRow of(EvidenceItem item) {
        return new EvidenceRow(item, label(item.type()), item.text(), label(item.status()), item.source().display());
    }

    public static String label(EvidenceType type) {
        return switch (type) {
            case EDUCATION -> "Education";
            case EXPERIENCE -> "Experience";
            case PROJECT -> "Project";
            case SKILL -> "Skill";
            case CERTIFICATION -> "Certification";
        };
    }

    public static String label(EvidenceStatus status) {
        return switch (status) {
            case VERIFIED -> "Verified";
            case INFERRED -> "Inferred";
        };
    }
}
