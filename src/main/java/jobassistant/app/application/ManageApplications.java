package jobassistant.app.application;

import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;
import jobassistant.app.document.ExportDocument;
import jobassistant.app.document.ManageDocuments;
import jobassistant.app.jobs.JobNotFoundException;
import jobassistant.app.port.Applications;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.UserApproval;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.ApprovalGate;
import jobassistant.domain.application.EarlierApplication;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.PackagedDocument;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.profile.ContactDetails;

/**
 * Prepares applications, changes them and takes the user's approval (SRS-45 to SRS-47, SRS-51). It
 * sends nothing.
 */
public final class ManageApplications {

    public static final int MAX_FIELD_NAME = 100;
    public static final int MAX_FIELD_VALUE = 4000;

    /** An application for the job, and whether it was made now or was there already. */
    public record Prepared(ApplicationEntry entry, boolean isNew) {
    }

    private final Transactions transactions;
    private final Applications applications;
    private final ApprovalGate gate;
    private final JobRepository jobs;
    private final ManageDocuments documents;
    private final ExportDocument exporter;
    private final Clock clock;

    public ManageApplications(Transactions transactions, Applications applications, ApprovalGate gate,
            JobRepository jobs, ManageDocuments documents, ExportDocument exporter, Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.applications = Objects.requireNonNull(applications, "applications");
        this.gate = Objects.requireNonNull(gate, "gate");
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.documents = Objects.requireNonNull(documents, "documents");
        this.exporter = Objects.requireNonNull(exporter, "exporter");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Every application, the last prepared first. */
    public List<ApplicationEntry> all() {
        return transactions.inTransaction(() -> applications.findAll().stream().map(this::entry).toList());
    }

    /** The saved documents an application for the job can use, oldest first. */
    public List<DocumentVersion> documentsFor(JobId job) {
        return documents.versions(job);
    }

    /**
     * The job's application that is not sent yet, or a new one with the newest resume and cover
     * letter and the contact details from the profile. A job can have no cover letter.
     *
     * @throws NoResumeException if the job has no saved resume
     * @throws jobassistant.domain.document.UnsupportedClaimsException if a claim or field is not supported now
     */
    public Prepared prepare(JobId id) {
        Objects.requireNonNull(id, "id");
        return transactions.inTransaction(() -> {
            Job job = jobs.findById(id).orElseThrow(JobNotFoundException::new);
            Optional<Application> open = applications.findAll().stream()
                    .filter(found -> found.content().job().equals(id) && found.appliedAt().isEmpty()).findFirst();
            if (open.isPresent()) {
                return new Prepared(entry(open.get()), false);
            }
            List<DocumentVersion> saved = documents.versions(id);
            List<PackagedDocument> packaged = new ArrayList<>();
            packaged.add(packaged(newest(saved, DocumentKind.RESUME).orElseThrow(NoResumeException::new)));
            newest(saved, DocumentKind.COVER_LETTER).map(this::packaged).ifPresent(packaged::add);
            Application prepared = new Application(ApplicationPackage.prepare(PackageId.random(), id,
                    job.url().filter(ManageApplications::isWebPage), packaged, fields(documents.contact())),
                    clock.instant(), Optional.empty());
            applications.save(prepared);
            return new Prepared(entry(prepared), true);
        });
    }

    /** Adds the field, or changes its value. A change voids the approval (SRS-47). */
    public ApplicationEntry setField(PackageId id, String name, String value) {
        String cleanName = text(name, "field name", MAX_FIELD_NAME);
        String cleanValue = text(value, "value", MAX_FIELD_VALUE);
        return change(id, content -> content.withField(cleanName, cleanValue));
    }

    public ApplicationEntry removeField(PackageId id, String name) {
        return change(id, content -> content.withoutField(name));
    }

    /**
     * Puts the version in the package, in place of the one of the same kind (SRS-47).
     *
     * @throws jobassistant.domain.document.UnsupportedClaimsException if a claim or field is not supported now
     */
    public ApplicationEntry useDocument(PackageId id, DocumentVersion version) {
        return change(id, content -> {
            if (!version.job().equals(content.job())) {
                throw new IllegalArgumentException("That document was written for another job.");
            }
            return content.withDocument(packaged(version));
        });
    }

    /**
     * The user approves the application as it was shown to them. Its claims are checked against the
     * evidence of this moment first (SRS-39).
     *
     * @param acknowledged the earlier applications the user was warned about and wants to go on with
     * @throws IllegalStateException if it changed since it was shown, or was sent already
     * @throws jobassistant.domain.document.UnsupportedClaimsException if a claim or field is not supported now
     */
    public ApprovalOutcome approve(ApplicationPackage shown, UserApproval approval,
            List<EarlierApplication> acknowledged) {
        Objects.requireNonNull(approval, "approval");
        return transactions.inTransaction(() -> {
            Application application = find(shown.id());
            if (application.appliedAt().isPresent() || !application.content().hash().equals(shown.hash())) {
                throw new IllegalStateException("The application changed since it was shown. Review it again.");
            }
            requireSupported(shown);
            List<EarlierApplication> earlier = earlier(application);
            if (!acknowledged.containsAll(earlier)) {
                return new ApprovalOutcome.AppliedBefore(earlier);
            }
            gate.approve(application.content(), approval);
            return new ApprovalOutcome.Approved(entry(application));
        });
    }

    private void requireSupported(ApplicationPackage content) {
        List<DocumentVersion> saved = documents.versions(content.job());
        for (PackagedDocument document : content.documents()) {
            documents.requireExportable(saved.stream().filter(version -> version.id().equals(document.version()))
                    .findFirst().orElseThrow(() -> new IllegalStateException("A document of the package is gone")));
        }
    }

    /** Those sent for the same job, or for the same position at the same company (SRS-51). */
    private List<EarlierApplication> earlier(Application application) {
        Job job = job(application);
        List<EarlierApplication> sameJob = new ArrayList<>();
        List<EarlierApplication> others = new ArrayList<>();
        for (Application sent : applications.findAll()) {
            sent.appliedAt().ifPresent(at -> {
                Job sentFor = job(sent);
                (sentFor.id().equals(job.id()) ? sameJob : others).add(new EarlierApplication(
                        sentFor.company().orElse(""), sentFor.title().orElse(""), at));
            });
        }
        List<EarlierApplication> earlier = new ArrayList<>(sameJob);
        earlier.addAll(EarlierApplication.sameAs(job, others));
        return earlier;
    }

    private ApplicationEntry change(PackageId id, UnaryOperator<ApplicationPackage> change) {
        return transactions.inTransaction(() -> {
            Application application = find(id);
            Application changed = application.withContent(change.apply(application.content()));
            applications.save(changed);
            return entry(changed);
        });
    }

    private Application find(PackageId id) {
        return applications.find(id).orElseThrow(() -> new IllegalStateException("That application no longer exists."));
    }

    private Job job(Application application) {
        return jobs.findById(application.content().job()).orElseThrow(JobNotFoundException::new);
    }

    private ApplicationEntry entry(Application application) {
        return new ApplicationEntry(application, job(application), gate.approvalOf(application.content()));
    }

    private PackagedDocument packaged(DocumentVersion version) {
        return new PackagedDocument(version.kind(), version.id(), exporter.content(version));
    }

    private static Optional<DocumentVersion> newest(List<DocumentVersion> saved, DocumentKind kind) {
        return saved.stream().filter(version -> version.kind() == kind).reduce((older, newer) -> newer);
    }

    private static Map<String, String> fields(ContactDetails contact) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("Full name", contact.fullName());
        fields.put("Email", contact.email());
        fields.put("Phone", contact.phone());
        fields.put("Location", contact.location());
        fields.values().removeIf(String::isBlank);
        return fields;
    }

    /** A listing could name an address that starts a program instead of showing a page. */
    private static boolean isWebPage(URI address) {
        return address.getHost() != null
                && ("https".equalsIgnoreCase(address.getScheme()) || "http".equalsIgnoreCase(address.getScheme()));
    }

    private static String text(String typed, String what, int max) {
        String clean = typed == null ? "" : typed.strip();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("Enter a " + what + ".");
        }
        if (clean.length() > max) {
            throw new IllegalArgumentException("The " + what + " can have at most " + max + " characters.");
        }
        return clean;
    }
}
