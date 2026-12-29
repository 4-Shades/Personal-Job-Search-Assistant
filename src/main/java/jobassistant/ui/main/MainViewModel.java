package jobassistant.ui.main;

import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.Executor;
import jobassistant.app.analysis.AnalyzeJob;
import jobassistant.app.discovery.DiscoverJobs;
import jobassistant.app.discovery.ManageSources;
import jobassistant.app.github.ImportRepositories;
import jobassistant.app.github.ManageGitHubAccount;
import jobassistant.app.importing.ImportDocument;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.jobs.ManageJobs;
import jobassistant.app.knowledge.ManageEvidence;
import jobassistant.app.knowledge.ManageProfile;
import jobassistant.app.port.DocumentReader;
import jobassistant.app.port.GitHubClient;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.app.setup.ManageOllamaSettings;
import jobassistant.ui.github.GitHubImportViewModel;
import jobassistant.ui.github.GitHubSettingsViewModel;
import jobassistant.ui.AnalysisAdapters;
import jobassistant.ui.DiscoveryAdapters;
import jobassistant.ui.jobs.JobsViewModel;
import jobassistant.ui.jobs.SourcesViewModel;
import jobassistant.ui.knowledge.EvidenceViewModel;
import jobassistant.ui.knowledge.ImportViewModel;
import jobassistant.ui.profile.ProfileViewModel;
import jobassistant.ui.setup.OllamaCheckViewModel;

/**
 * The main window after unlock (SRS-1): the Ollama status banner (SRS-3), the knowledge base,
 * profile and job views, and settings (SRS-2). Match details and document review follow.
 */
public final class MainViewModel {

    private final VaultSession session;
    private final OllamaCheckViewModel ollama;
    private final EvidenceViewModel evidence;
    private final ProfileViewModel profile;
    private final ImportViewModel importer;
    private final GitHubSettingsViewModel githubSettings;
    private final GitHubImportViewModel githubImport;
    private final JobsViewModel jobs;
    private final SourcesViewModel sources;

    /**
     * @param clock     the time and the user's time zone, for the date a job is found
     * @param discovery the gateway, readers and waiting for job discovery
     * @param analysis  the model and the thread for job analysis
     */
    public MainViewModel(VaultSession session, CheckOllama checkOllama, DocumentReader documentReader,
            GitHubClient github, Clock clock, DiscoveryAdapters discovery, AnalysisAdapters analysis,
            Executor background, Executor fx) {
        this.session = Objects.requireNonNull(session, "session");
        ManageOllamaSettings settings = new ManageOllamaSettings(session, checkOllama);
        // Checking stores what was typed first, so the banner and later LLM requests use the same endpoint.
        this.ollama = new OllamaCheckViewModel(settings::save, background, fx, settings.current());
        this.evidence = new EvidenceViewModel(new ManageEvidence(session.transactions(), session.evidence()));
        this.profile = new ProfileViewModel(
                new ManageProfile(session.transactions(), session.profile(), session.targets()));
        this.importer = new ImportViewModel(new ImportDocument(session.transactions(), documentReader,
                session.documents(), session.evidence(), session.profile()), background, fx, imported -> {
                    evidence.load();
                    profile.offer(imported.suggestions());
                });
        ManageGitHubAccount account = new ManageGitHubAccount(session.transactions(), session.credentials());
        this.githubSettings = new GitHubSettingsViewModel(account);
        this.githubImport = new GitHubImportViewModel(
                new ImportRepositories(session.transactions(), github, account, session.evidence()), background, fx,
                evidence::load);
        JobIntake intake = new JobIntake(session.transactions(), session.jobs(), session.duplicates(), clock);
        this.jobs = new JobsViewModel(new ManageJobs(session.transactions(), session.jobs(), session.duplicates()),
                intake, new AnalyzeJob(session.transactions(), session.jobs(), session.settings(), analysis.reader()),
                analysis.executor(), fx, clock.getZone());
        this.sources = new SourcesViewModel(new ManageSources(session.transactions(), session.sources()),
                new DiscoverJobs(session.transactions(), session.sources(), discovery.readers(), discovery.http(), intake,
                        clock, discovery.sleeper()),
                background, fx, jobs::reload);
    }

    /** Loads the views and checks Ollama at the stored address and model. */
    public void start() {
        evidence.load();
        profile.load();
        jobs.load();
        sources.load();
        githubSettings.load();
        ollama.check();
    }

    public OllamaCheckViewModel ollama() {
        return ollama;
    }

    public EvidenceViewModel evidence() {
        return evidence;
    }

    public ProfileViewModel profile() {
        return profile;
    }

    public ImportViewModel importer() {
        return importer;
    }

    public GitHubSettingsViewModel githubSettings() {
        return githubSettings;
    }

    public GitHubImportViewModel githubImport() {
        return githubImport;
    }

    public JobsViewModel jobs() {
        return jobs;
    }

    public SourcesViewModel sources() {
        return sources;
    }

    public String folderText() {
        return "Vault: " + session.dataFolder();
    }

    /** Locks the vault. */
    public void close() {
        session.close();
    }
}
