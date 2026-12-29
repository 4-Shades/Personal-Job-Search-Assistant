package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.port.JobRepository;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;

/**
 * Jobs kept in memory, listed in the order found like the JDBC repository. It refuses a second job
 * with the same source identifier or normalized URL, as the vault's unique constraints do.
 */
public final class InMemoryJobRepository implements JobRepository {

    private final Map<JobId, Job> jobs = new LinkedHashMap<>();

    @Override
    public synchronized void save(Job job) {
        for (Job other : jobs.values()) {
            if (other.id().equals(job.id())) {
                continue;
            }
            boolean sameSourceId = job.sourceJobId().isPresent() && other.source().equals(job.source())
                    && other.sourceJobId().equals(job.sourceJobId());
            boolean sameUrl = job.normalizedUrl().isPresent() && other.normalizedUrl().equals(job.normalizedUrl());
            if (sameSourceId || sameUrl) {
                throw new IllegalStateException("Unique constraint: a job with this source identifier or URL exists");
            }
        }
        jobs.put(job.id(), job);
    }

    @Override
    public synchronized Optional<Job> findById(JobId id) {
        return Optional.ofNullable(jobs.get(id));
    }

    @Override
    public synchronized List<Job> findAll() {
        List<Job> all = new ArrayList<>(jobs.values());
        all.sort(Comparator.comparing(Job::discoveredAt));
        return all;
    }

    @Override
    public synchronized void delete(JobId id) {
        jobs.remove(id);
    }

    public synchronized List<Job> all() {
        return findAll();
    }
}
