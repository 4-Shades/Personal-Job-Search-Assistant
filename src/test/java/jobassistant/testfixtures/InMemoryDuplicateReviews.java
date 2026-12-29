package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import jobassistant.app.port.DuplicateReviews;
import jobassistant.domain.job.JobPair;
import jobassistant.domain.job.MergedIdentity;

/** "Not a duplicate" decisions and merged identities kept in memory. */
public final class InMemoryDuplicateReviews implements DuplicateReviews {

    private final Set<JobPair> notDuplicates = new LinkedHashSet<>();
    private final List<MergedIdentity> merged = new ArrayList<>();

    @Override
    public synchronized Set<JobPair> notDuplicates() {
        return Set.copyOf(notDuplicates);
    }

    @Override
    public synchronized void markNotDuplicate(JobPair pair) {
        notDuplicates.add(pair);
    }

    @Override
    public synchronized List<MergedIdentity> mergedIdentities() {
        return List.copyOf(merged);
    }

    @Override
    public synchronized void recordMerged(MergedIdentity identity) {
        merged.add(identity);
    }
}
