package jobassistant.app.port;

import java.util.List;
import java.util.Optional;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;

/** The job source list (SRS-14), in the order added. Use inside {@link Transactions}. */
public interface SourceRepository {

    List<JobSourceEntry> findAll();

    Optional<JobSourceEntry> findById(SourceId id);

    /** Adds the source, or replaces the one with the same id. */
    void save(JobSourceEntry source);

    void delete(SourceId id);
}
