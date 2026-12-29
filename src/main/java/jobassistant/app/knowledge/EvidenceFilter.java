package jobassistant.app.knowledge;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;

/**
 * What the knowledge base view shows: an optional type and status, and text that must appear,
 * ignoring case, in the item's text or source.
 */
public record EvidenceFilter(Optional<EvidenceType> type, Optional<EvidenceStatus> status, String text) {

    private static final EvidenceFilter ALL = new EvidenceFilter(Optional.empty(), Optional.empty(), "");

    public EvidenceFilter {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(status, "status");
        text = text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
    }

    public static EvidenceFilter all() {
        return ALL;
    }

    public boolean matches(EvidenceItem item) {
        return type.map(wanted -> item.type() == wanted).orElse(true)
                && status.map(wanted -> item.status() == wanted).orElse(true)
                && (text.isEmpty()
                        || item.text().toLowerCase(Locale.ROOT).contains(text)
                        || item.source().display().toLowerCase(Locale.ROOT).contains(text));
    }
}
