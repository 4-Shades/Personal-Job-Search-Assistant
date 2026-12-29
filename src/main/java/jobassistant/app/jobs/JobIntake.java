package jobassistant.app.jobs;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import jobassistant.app.port.DuplicateReviews;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.job.Duplicate;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobDeduplicator;
import jobassistant.domain.job.Listing;
import jobassistant.domain.job.ListingNormalizer;

/**
 * Adds a listing as a job (SRS-13, SRS-17) unless it is already stored (SRS-18), and reports
 * stored jobs it may duplicate (SRS-19). Pasting uses it now; discovery will in phase 13.
 * The check and the insert run in one transaction, and the vault's unique constraints back the
 * rule if another writer gets there first (V12).
 */
public final class JobIntake {

    private final Transactions transactions;
    private final JobRepository jobs;
    private final DuplicateReviews reviews;
    private final Clock clock;
    private final ListingNormalizer normalizer = new ListingNormalizer();
    private final JobDeduplicator deduplicator = new JobDeduplicator();

    public JobIntake(Transactions transactions, JobRepository jobs, DuplicateReviews reviews, Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.reviews = Objects.requireNonNull(reviews, "reviews");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public IntakeOutcome accept(Listing listing) {
        Objects.requireNonNull(listing, "listing");
        Job candidate;
        try {
            candidate = normalizer.normalize(listing, clock.instant());
        } catch (IllegalArgumentException e) {
            return new IntakeOutcome.Rejected(e.getMessage());
        }
        return transactions.inTransaction(() -> {
            List<Job> stored = jobs.findAll();
            Optional<Duplicate> duplicate = deduplicator.findDuplicate(candidate, stored, reviews.mergedIdentities());
            if (duplicate.isPresent()) {
                Job existing = stored.stream().filter(job -> job.id().equals(duplicate.get().existing()))
                        .findFirst().orElseThrow();
                return new IntakeOutcome.Duplicate(existing);
            }
            jobs.save(candidate);
            return new IntakeOutcome.Saved(candidate,
                    deduplicator.possibleDuplicatesOf(candidate, stored, reviews.notDuplicates()));
        });
    }
}
