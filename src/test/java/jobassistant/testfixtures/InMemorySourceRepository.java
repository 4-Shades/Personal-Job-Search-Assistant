package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.port.SourceRepository;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;

/** Job sources kept in memory, in the order added. */
public final class InMemorySourceRepository implements SourceRepository {

    private final Map<SourceId, JobSourceEntry> sources = new LinkedHashMap<>();

    @Override
    public synchronized List<JobSourceEntry> findAll() {
        return new ArrayList<>(sources.values());
    }

    @Override
    public synchronized Optional<JobSourceEntry> findById(SourceId id) {
        return Optional.ofNullable(sources.get(id));
    }

    @Override
    public synchronized void save(JobSourceEntry source) {
        sources.put(source.id(), source);
    }

    @Override
    public synchronized void delete(SourceId id) {
        sources.remove(id);
    }
}
