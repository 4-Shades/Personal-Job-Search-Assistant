package jobassistant.infra.vault;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import jobassistant.app.port.Applications;
import jobassistant.app.port.CredentialStore;
import jobassistant.app.port.DocumentStore;
import jobassistant.app.port.DocumentVersions;
import jobassistant.app.port.DuplicateReviews;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.ProfileRepository;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.SourceRepository;
import jobassistant.app.port.SubmissionLog;
import jobassistant.app.port.TargetsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.app.port.VaultSession;
import jobassistant.app.port.WorkflowRuns;
import jobassistant.domain.application.Approvals;
import jobassistant.infra.persistence.JdbcApplications;
import jobassistant.infra.persistence.JdbcApprovals;
import jobassistant.infra.persistence.JdbcCredentialStore;
import jobassistant.infra.persistence.JdbcDocumentStore;
import jobassistant.infra.persistence.JdbcDocumentVersions;
import jobassistant.infra.persistence.JdbcDuplicateReviews;
import jobassistant.infra.persistence.JdbcEvidenceRepository;
import jobassistant.infra.persistence.JdbcJobRepository;
import jobassistant.infra.persistence.JdbcProfileRepository;
import jobassistant.infra.persistence.JdbcSettingsRepository;
import jobassistant.infra.persistence.JdbcSourceRepository;
import jobassistant.infra.persistence.JdbcSubmissionLog;
import jobassistant.infra.persistence.JdbcTargetsRepository;
import jobassistant.infra.persistence.JdbcTransactions;
import jobassistant.infra.persistence.JdbcWorkflowRuns;

/** An open {@link H2Vault} with its transactions and repositories. */
final class H2VaultSession implements VaultSession {

    private final Path dataFolder;
    private final H2Vault vault;
    private final JdbcTransactions transactions;
    private final SettingsRepository settings;
    private final EvidenceRepository evidence;
    private final ProfileRepository profile;
    private final JobRepository jobs;
    private final DuplicateReviews duplicates;
    private final SourceRepository sources;
    private final TargetsRepository targets;
    private final DocumentStore documents;
    private final DocumentVersions documentVersions;
    private final Applications applications;
    private final Approvals approvals;
    private final SubmissionLog submissionLog;
    private final CredentialStore credentials;
    private final WorkflowRuns workflowRuns;

    H2VaultSession(Path dataFolder, H2Vault vault) {
        this.dataFolder = Objects.requireNonNull(dataFolder, "dataFolder");
        this.vault = Objects.requireNonNull(vault, "vault");
        this.transactions = new JdbcTransactions(vault.dataSource());
        this.settings = new JdbcSettingsRepository(transactions);
        this.evidence = new JdbcEvidenceRepository(transactions, Clock.systemUTC());
        this.profile = new JdbcProfileRepository(transactions);
        this.jobs = new JdbcJobRepository(transactions);
        this.duplicates = new JdbcDuplicateReviews(transactions);
        this.sources = new JdbcSourceRepository(transactions);
        this.targets = new JdbcTargetsRepository(transactions);
        this.documents = new JdbcDocumentStore(transactions, Clock.systemUTC());
        this.documentVersions = new JdbcDocumentVersions(transactions);
        this.applications = new JdbcApplications(transactions);
        this.approvals = new JdbcApprovals(transactions);
        this.submissionLog = new JdbcSubmissionLog(transactions);
        this.credentials = new JdbcCredentialStore(transactions, Clock.systemUTC());
        this.workflowRuns = new JdbcWorkflowRuns(transactions);
    }

    @Override
    public Path dataFolder() {
        return dataFolder;
    }

    @Override
    public Transactions transactions() {
        return transactions;
    }

    @Override
    public SettingsRepository settings() {
        return settings;
    }

    @Override
    public EvidenceRepository evidence() {
        return evidence;
    }

    @Override
    public ProfileRepository profile() {
        return profile;
    }

    @Override
    public JobRepository jobs() {
        return jobs;
    }

    @Override
    public DuplicateReviews duplicates() {
        return duplicates;
    }

    @Override
    public SourceRepository sources() {
        return sources;
    }

    @Override
    public TargetsRepository targets() {
        return targets;
    }

    @Override
    public DocumentStore documents() {
        return documents;
    }

    @Override
    public DocumentVersions documentVersions() {
        return documentVersions;
    }

    @Override
    public Applications applications() {
        return applications;
    }

    @Override
    public Approvals approvals() {
        return approvals;
    }

    @Override
    public SubmissionLog submissionLog() {
        return submissionLog;
    }

    @Override
    public CredentialStore credentials() {
        return credentials;
    }

    @Override
    public WorkflowRuns workflowRuns() {
        return workflowRuns;
    }

    @Override
    public Optional<Path> migrationBackup() {
        return vault.migrationBackup();
    }

    @Override
    public void close() {
        vault.close();
    }
}
