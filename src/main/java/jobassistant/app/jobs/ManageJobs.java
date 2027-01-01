package jobassistant.app.jobs;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import jobassistant.app.port.Applications;
import jobassistant.app.port.DocumentVersions;
import jobassistant.app.port.DuplicateReviews;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.UserEdit;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.DuplicateFlag;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobDeduplicator;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.JobPair;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.MergedIdentity;
import jobassistant.domain.job.WorkArrangement;

/**
 * The stored jobs and the review of possible duplicates (SRS-19). Only the user resolves a flag:
 * "Not a duplicate" and "Merge" each need a {@link UserEdit}, so no import or scheduled run can
 * merge jobs on its own. The user can also correct what extraction found (SRS-24).
 */
public final class ManageJobs {

    private final Transactions transactions;
    private final JobRepository jobs;
    private final DuplicateReviews reviews;
    private final DocumentVersions documents;
    private final Applications applications;
    private final JobDeduplicator deduplicator = new JobDeduplicator();

    public ManageJobs(Transactions transactions, JobRepository jobs, DuplicateReviews reviews,
            DocumentVersions documents, Applications applications) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.reviews = Objects.requireNonNull(reviews, "reviews");
        this.documents = Objects.requireNonNull(documents, "documents");
        this.applications = Objects.requireNonNull(applications, "applications");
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
            documents.moveAll(duplicate, into);
            applications.moveAll(duplicate, into);
            // Delete first: the kept job may take over the merged job's URL, which must stay unique.
            jobs.delete(duplicate);
            jobs.save(filled);
            reviews.recordMerged(MergedIdentity.of(mergedAway, into));
            earlier.forEach(identity -> reviews.recordMerged(identity.keptAs(into)));
            return filled;
        });
    }

    /** The user adds a requirement that extraction missed (SRS-24). A corrected job counts as analyzed. */
    public Job addRequirement(JobId id, JobRequirement added, UserEdit edit) {
        return correct(id, edit, requirements -> {
            requireNew(added, requirements);
            requirements.add(added);
        });
    }

    /** The user corrects a requirement; it keeps its place (SRS-24). */
    public Job replaceRequirement(JobId id, JobRequirement current, JobRequirement replacement, UserEdit edit) {
        return correct(id, edit, requirements -> {
            int place = placeOf(current, requirements);
            requirements.remove(place);
            requireNew(replacement, requirements);
            requirements.add(place, replacement);
        });
    }

    /** The user removes a requirement the job does not have (SRS-24). */
    public Job removeRequirement(JobId id, JobRequirement removed, UserEdit edit) {
        return correct(id, edit, requirements -> requirements.remove(placeOf(removed, requirements)));
    }

    /** The user corrects the work arrangement, the minimum years and the deadline (SRS-24); empty is not stated. */
    public Job correctStated(JobId id, WorkArrangement arrangement, OptionalInt years, Optional<LocalDate> deadline,
            UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        return transactions.inTransaction(() -> {
            Job corrected = find(id).withStated(arrangement, years, deadline, AnalysisState.ANALYZED);
            jobs.save(corrected);
            return corrected;
        });
    }

    private Job correct(JobId id, UserEdit edit, Consumer<List<JobRequirement>> correction) {
        Objects.requireNonNull(edit, "edit");
        return transactions.inTransaction(() -> {
            Job job = find(id);
            List<JobRequirement> requirements = new ArrayList<>(job.requirements());
            correction.accept(requirements);
            Job corrected = job.withRequirements(requirements, AnalysisState.ANALYZED);
            jobs.save(corrected);
            return corrected;
        });
    }

    private static int placeOf(JobRequirement requirement, List<JobRequirement> requirements) {
        int place = requirements.indexOf(requirement);
        if (place < 0) {
            throw new IllegalArgumentException("\"" + requirement.text() + "\" is no longer listed for this job");
        }
        return place;
    }

    /** The same text twice in one category would count twice in the score. */
    private static void requireNew(JobRequirement added, List<JobRequirement> requirements) {
        if (requirements.stream().anyMatch(listed -> listed.category() == added.category()
                && listed.text().equalsIgnoreCase(added.text()))) {
            throw new IllegalArgumentException("\"" + added.text() + "\" is already listed as a "
                    + added.category().name().toLowerCase(Locale.ROOT));
        }
    }

    private Job find(JobId id) {
        return jobs.findById(Objects.requireNonNull(id, "id")).orElseThrow(JobNotFoundException::new);
    }
}
