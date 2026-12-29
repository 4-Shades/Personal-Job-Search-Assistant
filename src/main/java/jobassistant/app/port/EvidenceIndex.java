package jobassistant.app.port;

import java.util.Collection;
import java.util.List;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;

/** The in-memory vector index over the evidence (SRS-78). The vault stays the system of record. */
public interface EvidenceIndex {

    /** Makes the index hold exactly these items: new, edited and deleted ones are all taken over (SRS-11). */
    void update(Collection<EvidenceItem> items);

    /** Every item with the status, most similar to the text first. */
    List<Hit> search(String text, EvidenceStatus status);

    /** Cosine similarity of two texts that need not be in the index. */
    double similarity(String text, String other);

    int size();

    /** @param similarity cosine similarity, 1 for the same direction */
    record Hit(EvidenceItem item, double similarity) {
    }
}
