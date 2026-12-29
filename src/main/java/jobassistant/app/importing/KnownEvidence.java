package jobassistant.app.importing;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceType;

/**
 * The evidence the knowledge base already has, by type and text ignoring case and source. Imports
 * skip what is known, so importing again adds nothing.
 */
public final class KnownEvidence {

    private final Set<String> keys = new HashSet<>();

    private KnownEvidence() {
    }

    public static KnownEvidence of(Collection<EvidenceItem> items) {
        KnownEvidence known = new KnownEvidence();
        items.forEach(item -> known.addIfNew(item.type(), item.text()));
        return known;
    }

    /** True, and remembered, if no item of this type has this text yet. */
    public boolean addIfNew(EvidenceType type, String text) {
        return keys.add(type + "|" + text.strip().toLowerCase(Locale.ROOT));
    }
}
