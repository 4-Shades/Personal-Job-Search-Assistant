package jobassistant.app.port;

import java.util.List;
import java.util.Set;
import jobassistant.domain.job.JobPair;
import jobassistant.domain.job.MergedIdentity;

/**
 * The user's decisions on possible duplicates (SRS-19): pairs marked "Not a duplicate", and the
 * identities of jobs merged away. Deleting a job removes its entries. Use inside {@link Transactions}.
 */
public interface DuplicateReviews {

    Set<JobPair> notDuplicates();

    /** Recording a pair twice keeps one entry. */
    void markNotDuplicate(JobPair pair);

    List<MergedIdentity> mergedIdentities();

    void recordMerged(MergedIdentity identity);
}
