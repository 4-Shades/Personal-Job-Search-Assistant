package jobassistant.app.document;

import java.time.Clock;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import jobassistant.app.port.DocumentVersions;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.ProfileRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.document.ClaimFacts;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentReview;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;

/** Saves documents as versions and checks them against the evidence as it is now (SRS-39, SRS-44). */
public final class ManageDocuments {

    private final Transactions transactions;
    private final DocumentVersions versions;
    private final JobRepository jobs;
    private final EvidenceRepository evidence;
    private final ProfileRepository profiles;
    private final Set<String> technologies;
    private final Clock clock;

    /** @param technologies names a claim may use only if the evidence or profile does */
    public ManageDocuments(Transactions transactions, DocumentVersions versions, JobRepository jobs,
            EvidenceRepository evidence, ProfileRepository profiles, Set<String> technologies, Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.versions = Objects.requireNonNull(versions, "versions");
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.evidence = Objects.requireNonNull(evidence, "evidence");
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.technologies = Set.copyOf(technologies);
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Every version for the job, oldest first. */
    public List<DocumentVersion> versions(JobId job) {
        return transactions.inTransaction(() -> versions.findByJob(job));
    }

    /**
     * Saves the document as the next version for the job; earlier versions stay as they are. Empty
     * if the job no longer exists.
     */
    public Optional<DocumentVersion> save(JobId job, DocumentBody body) {
        Objects.requireNonNull(body, "body");
        return transactions.inTransaction(() -> jobs.findById(job).map(found -> {
            int last = versions.findByJob(job).stream().filter(version -> version.kind() == body.kind())
                    .mapToInt(DocumentVersion::number).max().orElse(0);
            DocumentVersion next = new DocumentVersion(DocumentVersionId.random(), job, last + 1, body,
                    clock.instant());
            versions.add(next);
            return next;
        }));
    }

    /** Checks a saved version against the evidence, profile and job of this moment. */
    public DocumentReview review(DocumentVersion version) {
        return transactions.inTransaction(() -> version.body().review(facts(jobs.findById(version.job()))));
    }

    /** The evidence in the order it was added. Use inside a transaction. */
    List<EvidenceItem> evidence() {
        return evidence.findAll();
    }

    /** What claims for this job are checked against. Use inside a transaction. */
    ClaimFacts facts(Optional<Job> job) {
        Set<String> watched = new HashSet<>(technologies);
        // Skills the job words as activities, such as "testing", are ordinary words, not names.
        job.stream().flatMap(found -> found.requirements().stream())
                .filter(requirement -> requirement.category() != RequirementCategory.SKILL)
                .map(JobRequirement::text).forEach(watched::add);
        return ClaimFacts.of(evidence.findAll(), profiles.load(), watched, YearMonth.now(clock));
    }
}
