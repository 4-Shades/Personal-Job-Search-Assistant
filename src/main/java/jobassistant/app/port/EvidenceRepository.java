package jobassistant.app.port;

import java.util.List;
import java.util.Optional;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;

/** Stored evidence items (SRS-8, SRS-9). Use inside {@link Transactions}. */
public interface EvidenceRepository {

    /** Adds the item, or replaces the stored item with the same id. */
    void save(EvidenceItem item);

    Optional<EvidenceItem> findById(EvidenceId id);

    List<EvidenceItem> findAll();

    void delete(EvidenceId id);
}
