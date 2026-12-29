package jobassistant.testfixtures;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;

/** Evidence kept in memory, in the order it was first saved. */
public final class InMemoryEvidenceRepository implements EvidenceRepository {

    private final Map<EvidenceId, EvidenceItem> items = new LinkedHashMap<>();

    @Override
    public synchronized void save(EvidenceItem item) {
        items.put(item.id(), item);
    }

    @Override
    public synchronized Optional<EvidenceItem> findById(EvidenceId id) {
        return Optional.ofNullable(items.get(id));
    }

    @Override
    public synchronized List<EvidenceItem> findAll() {
        return List.copyOf(items.values());
    }

    @Override
    public synchronized void delete(EvidenceId id) {
        items.remove(id);
    }
}
