package jobassistant.testfixtures;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import jobassistant.app.port.Applications;
import jobassistant.app.port.CredentialStore;
import jobassistant.app.port.DocumentStore;
import jobassistant.app.port.DocumentVersions;
import jobassistant.app.port.DuplicateReviews;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.PassphraseRejectedException;
import jobassistant.app.port.ProfileRepository;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.SourceRepository;
import jobassistant.app.port.SubmissionLog;
import jobassistant.app.port.TargetsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.app.port.UpgradeFailedException;
import jobassistant.app.port.VaultInUseException;
import jobassistant.app.port.VaultSession;
import jobassistant.app.port.Vaults;
import jobassistant.app.port.WorkflowRuns;
import jobassistant.domain.application.Approvals;
import jobassistant.domain.match.Weights;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.Workflow;

/**
 * Vaults in memory: a passphrase and stored settings, evidence, profile, targets, imported
 * files, credentials, jobs, generated documents, applications, duplicate decisions and job sources per folder.
 */
public final class FakeVaults implements Vaults {

    private final Map<Path, String> passphrases = new HashMap<>();
    private final Map<Path, Stores> stores = new HashMap<>();
    private final Set<Path> inUse = new HashSet<>();
    private Path failedUpgradeBackup;

    /** A vault that already exists in the folder. */
    public synchronized FakeVaults existing(Path folder, String passphrase) {
        passphrases.put(folder, passphrase);
        stores.put(folder, new Stores());
        return this;
    }

    /** Another process has the vault in this folder open. */
    public synchronized void openElsewhere(Path folder) {
        inUse.add(folder);
    }

    /** The next open fails its upgrade, with this backup. */
    public synchronized void failUpgrade(Path backup) {
        failedUpgradeBackup = backup;
    }

    @Override
    public synchronized boolean exists(Path folder) {
        return passphrases.containsKey(folder);
    }

    @Override
    public synchronized VaultSession create(Path folder, char[] passphrase) {
        if (exists(folder)) {
            throw new IllegalStateException("A vault already exists in " + folder);
        }
        existing(folder, new String(passphrase));
        return new Session(folder, stores.get(folder));
    }

    @Override
    public synchronized VaultSession open(Path folder, char[] passphrase) {
        if (!exists(folder)) {
            throw new IllegalStateException("No vault in " + folder);
        }
        if (inUse.contains(folder)) {
            throw new VaultInUseException();
        }
        if (!passphrases.get(folder).equals(new String(passphrase))) {
            throw new PassphraseRejectedException();
        }
        if (failedUpgradeBackup != null) {
            throw new UpgradeFailedException("The vault upgrade failed", failedUpgradeBackup);
        }
        return new Session(folder, stores.get(folder));
    }

    private static final class InMemorySettings implements SettingsRepository {

        private OllamaEndpoint endpoint = OllamaEndpoint.defaults();
        private Weights weights = Weights.defaults();
        private final Map<Workflow, Schedule> schedules = new HashMap<>();
        private boolean trayMode;
        private MailSettings mail;

        @Override
        public synchronized boolean trayMode() {
            return trayMode;
        }

        @Override
        public synchronized void saveTrayMode(boolean on) {
            trayMode = on;
        }

        @Override
        public synchronized Optional<MailSettings> mail() {
            return Optional.ofNullable(mail);
        }

        @Override
        public synchronized void saveMail(MailSettings newMail) {
            mail = newMail;
        }

        @Override
        public synchronized Schedule schedule(Workflow workflow) {
            return schedules.getOrDefault(workflow, Schedule.off());
        }

        @Override
        public synchronized void saveSchedule(Workflow workflow, Schedule schedule) {
            schedules.put(workflow, schedule);
        }

        @Override
        public synchronized Weights weights() {
            return weights;
        }

        @Override
        public synchronized void saveWeights(Weights newWeights) {
            weights = newWeights;
        }

        @Override
        public synchronized OllamaEndpoint ollamaEndpoint() {
            return endpoint;
        }

        @Override
        public synchronized void saveOllamaEndpoint(OllamaEndpoint newEndpoint) {
            endpoint = newEndpoint;
        }
    }

    /** What one vault holds. */
    private static final class Stores {
        final InMemorySettings settings = new InMemorySettings();
        final InMemoryEvidenceRepository evidence = new InMemoryEvidenceRepository();
        final InMemoryProfileRepository profile = new InMemoryProfileRepository();
        final InMemoryTargetsRepository targets = new InMemoryTargetsRepository();
        final InMemoryDocumentStore documents = new InMemoryDocumentStore();
        final InMemoryCredentialStore credentials = new InMemoryCredentialStore();
        final InMemoryJobRepository jobs = new InMemoryJobRepository();
        final InMemoryDuplicateReviews duplicates = new InMemoryDuplicateReviews();
        final InMemoryDocumentVersions documentVersions = new InMemoryDocumentVersions();
        final InMemoryApplications applications = new InMemoryApplications();
        final InMemoryApprovals approvals = new InMemoryApprovals();
        final InMemorySubmissionLog submissionLog = new InMemorySubmissionLog();
        final InMemorySourceRepository sources = new InMemorySourceRepository();
        final InMemoryWorkflowRuns workflowRuns = new InMemoryWorkflowRuns();
    }

    private record Session(Path dataFolder, Stores stores) implements VaultSession {

        @Override
        public Transactions transactions() {
            return new ImmediateTransactions();
        }

        @Override
        public SettingsRepository settings() {
            return stores.settings;
        }

        @Override
        public EvidenceRepository evidence() {
            return stores.evidence;
        }

        @Override
        public ProfileRepository profile() {
            return stores.profile;
        }

        @Override
        public TargetsRepository targets() {
            return stores.targets;
        }

        @Override
        public DocumentStore documents() {
            return stores.documents;
        }

        @Override
        public DocumentVersions documentVersions() {
            return stores.documentVersions;
        }

        @Override
        public Applications applications() {
            return stores.applications;
        }

        @Override
        public Approvals approvals() {
            return stores.approvals;
        }

        @Override
        public SubmissionLog submissionLog() {
            return stores.submissionLog;
        }

        @Override
        public CredentialStore credentials() {
            return stores.credentials;
        }

        @Override
        public JobRepository jobs() {
            return stores.jobs;
        }

        @Override
        public DuplicateReviews duplicates() {
            return stores.duplicates;
        }

        @Override
        public SourceRepository sources() {
            return stores.sources;
        }

        @Override
        public WorkflowRuns workflowRuns() {
            return stores.workflowRuns;
        }

        @Override
        public Optional<Path> migrationBackup() {
            return Optional.empty();
        }

        @Override
        public void close() {
        }
    }
}
