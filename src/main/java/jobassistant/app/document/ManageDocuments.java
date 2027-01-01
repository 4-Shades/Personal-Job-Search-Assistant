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
import jobassistant.domain.document.Claim;
import jobassistant.domain.document.ClaimFacts;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentDraft;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentOutline;
import jobassistant.domain.document.DocumentReview;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.document.ResumeAssembler;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.profile.ContactDetails;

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
        return open(version).review();
    }

    /** A saved version to edit, checked against the evidence, profile and job of this moment. */
    public DocumentDraft open(DocumentVersion version) {
        return DocumentDraft.open(version.body(), currentFacts(version.job()));
    }

    /** Replaces the claim with the same id and checks it again (SRS-41). Nothing is saved yet. */
    public DocumentDraft change(JobId job, DocumentDraft draft, Claim changed) {
        return draft.change(changed, currentFacts(job));
    }

    /** Checks again what a change of the evidence or profile affects. */
    public DocumentDraft recheck(JobId job, DocumentDraft draft) {
        return draft.recheck(currentFacts(job));
    }

    /** Copies the employers, education and certifications from the profile again. */
    public DocumentDraft useCurrentProfile(JobId job, DocumentDraft draft) {
        ClaimFacts facts = currentFacts(job);
        return draft.withFields(ResumeAssembler.fields(facts.profile(), facts.today()), facts);
    }

    /** Whether a resume generated now would show other employers, education or certifications. */
    public boolean isProfileNewer(DocumentDraft draft) {
        return draft.body().kind() == DocumentKind.RESUME && !draft.body().fields().equals(ResumeAssembler.fields(
                transactions.inTransaction(profiles::load), YearMonth.now(clock)));
    }

    /** The items a claim can be linked to. */
    public List<EvidenceItem> verifiedEvidence() {
        return transactions.inTransaction(evidence::findAll).stream().filter(EvidenceItem::isVerified).toList();
    }

    public ContactDetails contact() {
        return transactions.inTransaction(profiles::loadContact);
    }

    /** @throws jobassistant.domain.document.UnsupportedClaimsException if a claim or field is not supported now */
    public void requireExportable(DocumentVersion version) {
        exportableLines(version);
    }

    /**
     * What an exported file shows.
     *
     * @throws jobassistant.domain.document.UnsupportedClaimsException if a claim or field is not supported now
     */
    List<DocumentOutline.Line> exportableLines(DocumentVersion version) {
        return transactions.inTransaction(() -> {
            ClaimFacts facts = facts(jobs.findById(version.job()));
            version.body().review(facts).requireExportable(facts);
            return DocumentOutline.of(version.body(), profiles.loadContact());
        });
    }

    private ClaimFacts currentFacts(JobId job) {
        return transactions.inTransaction(() -> facts(jobs.findById(job)));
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
