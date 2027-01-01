package jobassistant.testfixtures;

import static jobassistant.testfixtures.DocumentBuilder.aLetter;
import static jobassistant.testfixtures.DocumentBuilder.aResume;
import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import jobassistant.app.application.ApplicationEntry;
import jobassistant.app.application.ApplyManually;
import jobassistant.app.application.ApprovalOutcome;
import jobassistant.app.application.ManageApplications;
import jobassistant.app.document.ExportDocument;
import jobassistant.app.document.ManageDocuments;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.application.ApprovalGate;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.SubmissionAttempt;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.Section;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.Job;
import jobassistant.domain.profile.ContactDetails;

/** A vault with two jobs, each with a validated resume, the first also with a cover letter. All synthetic. */
public final class ApplicationsFixture {

    public static final Instant NOW = Instant.parse("2027-01-15T08:00:00Z");
    public static final ZoneId MANILA = ZoneId.of("Asia/Manila");

    public final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    public final MutableClock clock = new MutableClock(NOW, MANILA);
    public final FakeDesktop desktop = new FakeDesktop();
    public final EvidenceItem api = anEvidence().project("REST API").build();
    public final Job backend = aJob().title("Backend Developer").company("Acme Corp")
            .url("https://jobs.example.com/apply/1").build();
    public final Job tester = aJob().title("Tester").company("Example Co").url("https://jobs.example.com/apply/2")
            .build();
    public final ManageDocuments documents = new ManageDocuments(vault.transactions(), vault.documentVersions(),
            vault.jobs(), vault.evidence(), vault.profile(), Set.of(), clock);
    public final ApprovalGate gate = new ApprovalGate(vault.approvals(), clock);
    public final ManageApplications manage = new ManageApplications(vault.transactions(), vault.applications(), gate,
            vault.jobs(), documents, new ExportDocument(documents, lines -> lines.toString()
                    .getBytes(StandardCharsets.UTF_8)), clock);
    public final ApplyManually apply = new ApplyManually(vault.transactions(), vault.applications(), gate,
            vault.submissionLog(), desktop, clock);
    public final DocumentVersion resume;
    public final DocumentVersion letter;

    public ApplicationsFixture() {
        vault.evidence().save(api);
        vault.profile().saveContact(new ContactDetails("Juan Dela Cruz", "juan@example.com", "", "Manila"));
        vault.jobs().save(backend);
        vault.jobs().save(tester);
        resume = saveResume(backend, "Built a REST API");
        letter = documents.save(backend.id(), aLetter().claim(Section.LETTER, "I built a REST API.", api).build())
                .orElseThrow();
        saveResume(tester, "Built a REST API");
    }

    public DocumentVersion saveResume(Job job, String claim) {
        return documents.save(job.id(), aResume().claim(Section.PROJECTS, claim, api).build()).orElseThrow();
    }

    /** Approves the application as it is stored, after the warnings about earlier ones. */
    public ApplicationEntry approved(ApplicationEntry entry) {
        ApprovalOutcome outcome = manage.approve(entry.application().content(), UserApprovalFixture.token(), List.of());
        if (outcome instanceof ApprovalOutcome.AppliedBefore before) {
            outcome = manage.approve(entry.application().content(), UserApprovalFixture.token(), before.earlier());
        }
        return ((ApprovalOutcome.Approved) outcome).entry();
    }

    public ApplicationEntry stored(PackageId id) {
        return manage.all().stream().filter(entry -> entry.application().id().equals(id)).findFirst().orElseThrow();
    }

    public List<SubmissionAttempt.State> logged(PackageId id) {
        return vault.submissionLog().of(id).stream().map(SubmissionAttempt::state).toList();
    }
}
