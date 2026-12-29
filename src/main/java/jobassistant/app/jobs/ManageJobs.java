package jobassistant.app.jobs;

import java.util.List;
import java.util.Objects;
import jobassistant.app.port.DuplicateReviews;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.UserEdit;
import jobassistant.domain.job.DuplicateFlag;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobDeduplicator;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.JobPair;
import jobassistant.domain.job.MergedIdentity;

/**
 * The stored jobs and the review of possible duplicates (SRS-19). Only the user resolves a flag:
 * "Not a duplicate" and "Merge" each need a {@link UserEdit}, so no import or scheduled run can
 * merge jobs on its own.
 */
public final class ManageJobs {

    private final Transactions transactions;
    private final JobRepository jobs;
    private final DuplicateReviews reviews;
    private final JobDeduplicator deduplicator = new JobDeduplicator();

    public ManageJobs(Transactions transactions, JobRepository jobs, DuplicateReviews reviews) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.reviews = Objects.requireNonNull(reviews, "reviews");
    }

    /** Every job, in the order found. */
    public List<Job> all() {
        return transactions.inTransaction(jobs::findAll);
    }

    /** The open possible-duplicate flags. */
    public List<DuplicateFlag> flags() {
        return transactions.inTransaction(() -> deduplicator.flags(jobs.findAll(), reviews.notDuplicates()));
    }

    /** The user says the two jobs are different: the flag is not raised again for them. */
    public void notDuplicate(JobId job, JobId of, UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        transactions.run(() -> {
            find(job);
            find(of);
            reviews.markNotDuplicate(JobPair.of(job, of));
        });
    }

    /**
     * The user says {@code duplicate} is the same job as {@code into}: {@code into} is kept, with
     * anything it does not state taken from {@code duplicate}, and {@code duplicate} is deleted.
     * Its source identifier and URL are kept, so fetching it again finds the kept job (SRS-18).
     *
     * @return the kept job
     */
    public Job merge(JobId duplicate, JobId into, UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        return transactions.inTransaction(() -> {
            Job mergedAway = find(duplicate);
            Job kept = find(into);
            List<Job> flagged = deduplicator.possibleDuplicatesOf(mergedAway, List.of(kept), reviews.notDuplicates());
            if (flagged.isEmpty()) {
                throw new IllegalArgumentException("Only jobs flagged as possible duplicates can be merged");
            }
            List<MergedIdentity> earlier = reviews.mergedIdentities().stream()
                    .filter(identity -> identity.keptJob().equals(duplicate)).toList();
            Job filled = kept.filledFrom(mergedAway);
            // Delete first: the kept job may take over the merged job's URL, which must stay unique.
            jobs.delete(duplicate);
            jobs.save(filled);
            reviews.recordMerged(MergedIdentity.of(mergedAway, into));
            earlier.forEach(identity -> reviews.recordMerged(identity.keptAs(into)));
            return filled;
        });
    }

    private Job find(JobId id) {
        return jobs.findById(Objects.requireNonNull(id, "id")).orElseThrow(JobNotFoundException::new);
    }
}
