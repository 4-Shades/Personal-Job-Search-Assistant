package jobassistant.testfixtures;

import jobassistant.app.port.TargetsRepository;
import jobassistant.domain.profile.JobTargets;

/** Job targets kept in memory. */
public final class InMemoryTargetsRepository implements TargetsRepository {

    private volatile JobTargets targets = JobTargets.none();

    @Override
    public JobTargets load() {
        return targets;
    }

    @Override
    public void save(JobTargets newTargets) {
        targets = newTargets;
    }
}
