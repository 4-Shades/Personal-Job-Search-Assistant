package jobassistant.ui.main;

import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.Executor;
import jobassistant.app.application.ApplyManually;
import jobassistant.app.application.ManageApplications;
import jobassistant.app.discovery.ManageSources;
import jobassistant.app.document.ExportDocument;
import jobassistant.app.document.ManageDocuments;
import jobassistant.app.github.ImportRepositories;
import jobassistant.app.github.ManageGitHubAccount;
import jobassistant.app.importing.ImportDocument;
import jobassistant.app.jobs.ManageJobs;
import jobassistant.app.knowledge.ManageEvidence;
import jobassistant.app.knowledge.ManageProfile;
import jobassistant.app.matching.ManageWeights;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.app.notify.ManageNotifications;
import jobassistant.app.notify.ReportFailure;
import jobassistant.app.port.DocumentReader;
import jobassistant.app.port.GitHubClient;
import jobassistant.app.port.Notifier;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.app.setup.ManageOllamaSettings;
import jobassistant.app.workflow.RunRecorder;
import jobassistant.app.workflow.Workflows;
import jobassistant.domain.application.ApprovalGate;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;
import jobassistant.infra.document.DocxExporter;
import jobassistant.ui.Async;
import jobassistant.ui.AutomationAdapters;
import jobassistant.ui.DesktopAdapters;
import jobassistant.ui.application.ApplicationsViewModel;
import jobassistant.ui.automation.AutomationViewModel;
import jobassistant.ui.document.DocumentsViewModel;
import jobassistant.ui.github.GitHubImportViewModel;
import jobassistant.ui.github.GitHubSettingsViewModel;
import jobassistant.ui.jobs.JobsViewModel;
import jobassistant.ui.jobs.SourcesViewModel;
import jobassistant.ui.knowledge.EvidenceViewModel;
import jobassistant.ui.knowledge.ImportViewModel;
import jobassistant.ui.matching.WeightsViewModel;
import jobassistant.ui.notifications.NotificationsViewModel;
import jobassistant.ui.profile.ProfileViewModel;
import jobassistant.ui.setup.OllamaCheckViewModel;
import jobassistant.ui.tray.Tray;
import jobassistant.wiring.AnalysisAdapters;
import jobassistant.wiring.DiscoveryAdapters;
import jobassistant.wiring.MatchingAdapters;
import jobassistant.wiring.WorkflowServices;

/**
 * The main window after unlock (SRS-1): the Ollama status banner (SRS-3), the knowledge base,
 * profile, job, document and application views, and settings (SRS-2).
 */
public final class MainViewModel {

    private final VaultSession session;
    private final OllamaCheckViewModel ollama;
    private final EvidenceViewModel evidence;
    private final ProfileViewModel profile;
    private final ImportViewModel importer;
    private final GitHubSettingsViewModel githubSettings;
    private final GitHubImportViewModel githubImport;
    private final MatchEvidence matchEvidence;
    private final Executor matchingExecutor;
    private final Executor fx;
    private final JobsViewModel jobs;
    private final DocumentsViewModel documents;
    private final ApplicationsViewModel applications;
    private final WeightsViewModel weights;
    private final SourcesViewModel sources;
    private final AutomationViewModel automation;
    private final NotificationsViewModel notifications;
    private final ReportFailure report;
    private final Tray tray;
    private final Executor background;

    /**
     * @param clock     the time and the user's time zone, for the date a job is found
     * @param discovery the gateway, readers and waiting for job discovery
     * @param analysis  the model and the thread for job analysis and drafting
     * @param matching  the embedding model and the thread for evidence matching
     * @param automate  the timer and the thread for workflow runs
     * @param desktop   the tray, starting at login, email and the browser
     */
    public MainViewModel(VaultSession session, CheckOllama checkOllama, DocumentReader documentReader,
            GitHubClient github, Clock clock, DiscoveryAdapters discovery, AnalysisAdapters analysis,
            MatchingAdapters matching, AutomationAdapters automate, DesktopAdapters desktop, Executor background,
            Executor fx) {
        this.session = Objects.requireNonNull(session, "session");
        ManageOllamaSettings settings = new ManageOllamaSettings(session, checkOllama);
        // Checking stores what was typed first, so the banner and later LLM requests use the same endpoint.
        this.ollama = new OllamaCheckViewModel(settings::save, background, fx, settings.current());
        this.evidence = new EvidenceViewModel(new ManageEvidence(session.transactions(), session.evidence()),
                this::rescoreJobs);
        this.profile = new ProfileViewModel(
                new ManageProfile(session.transactions(), session.profile(), session.targets()), this::rescoreJobs);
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
        this.background = background;
        this.tray = desktop.tray();
        this.report = new ReportFailure(session.transactions(), session.workflowRuns(), session.settings(),
                session.credentials(), desktop.mail(), clock.getZone());
        this.notifications = new NotificationsViewModel(new ManageNotifications(session.transactions(),
                session.settings(), session.credentials(), desktop.mail()), desktop.loginStart(), tray::supported,
                background, fx);
        WorkflowServices services = WorkflowServices.over(session, notifier(), clock, discovery, analysis, matching);
        ManageDocuments versions = services.versions();
        Workflows workflows = services.workflows();
        this.matchEvidence = services.matching();
        this.matchingExecutor = matching.executor();
        this.fx = fx;
        this.jobs = new JobsViewModel(new ManageJobs(session.transactions(), session.jobs(), session.duplicates(),
                session.documentVersions(), session.applications()), services.intake(), workflows::analyze, analysis.executor(), services.scoring(),
                matching.executor(), fx, clock.getZone());
        ExportDocument exporter = new ExportDocument(versions, new DocxExporter());
        this.documents = new DocumentsViewModel(workflows::generate, versions, exporter, jobs.selected(), analysis.executor(), background, fx,
                clock.getZone());
        ApprovalGate gate = new ApprovalGate(session.approvals(), clock);
        this.applications = new ApplicationsViewModel(
                new ManageApplications(session.transactions(), session.applications(), gate, session.jobs(), versions,
                        exporter, clock),
                new ApplyManually(session.transactions(), session.applications(), gate, session.submissionLog(),
                        desktop.pages(), clock), jobs.selected(), background, fx, clock.getZone());
        this.weights = new WeightsViewModel(new ManageWeights(session.transactions(), session.settings()),
                this::rescoreJobs);
        this.sources = new SourcesViewModel(new ManageSources(session.transactions(), session.sources()),
                workflows::discover, automate.executor(), fx, clock.getZone(), jobs::reload);
        this.automation = new AutomationViewModel(services.scheduler(), workflows, services.recorder(),
                () -> automate.notices().take(session.dataFolder()), automate.ticker(), automate.executor(), fx,
                clock.getZone(), this::showResultsOf);
    }

    /** Runs are recorded only after the constructor, when {@link #automation} is there. */
    private Notifier notifier() {
        return new Notifier() {
            @Override
            public void runFailed(WorkflowRun run) {
                automation.runFailed(run);
                // The user has just unlocked the vault, and sees the notice of a run that was cut off.
                if (!run.message().equals(RunRecorder.INTERRUPTED)) {
                    reportOutsideWindow(run);
                }
            }

            @Override
            public void runRecorded(WorkflowRun run) {
                automation.runRecorded(run);
            }
        };
    }

    private void reportOutsideWindow(WorkflowRun run) {
        if (report.isNews(run)) {
            tray.notify(report.title(run), report.text(run));
        }
        Async.run(background, fx, () -> {
            report.email(run);
            return true;
        }, sent -> { }, failure -> notifications.mailFailed(failure.getMessage()));
    }

    private void showResultsOf(Workflow workflow) {
        switch (workflow) {
            case DISCOVERY, ANALYSIS -> jobs.reload();
            case DOCUMENTS -> documents.reload();
        }
    }

    /** Loads the views, rebuilds the evidence index (SRS-78) and checks Ollama at the stored address and model. */
    public void start() {
        Async.run(matchingExecutor, fx, () -> {
            matchEvidence.rebuildIndex();
            return true;
        }, done -> { }, failure -> { /* Matching a job tries again, and reports it. */ });
        evidence.load();
        profile.load();
        jobs.load();
        applications.load();
        sources.load();
        weights.load();
        githubSettings.load();
        notifications.load();
        ollama.check();
        automation.start();
    }

    /** The scores and the check of the shown document follow the evidence and profile as they are now (SRS-11, SRS-29). */
    private void rescoreJobs() {
        jobs.rescore();
        documents.refresh();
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

    public DocumentsViewModel documents() {
        return documents;
    }

    public ApplicationsViewModel applications() {
        return applications;
    }

    public WeightsViewModel weights() {
        return weights;
    }

    public SourcesViewModel sources() {
        return sources;
    }

    public NotificationsViewModel notifications() {
        return notifications;
    }

    public AutomationViewModel automation() {
        return automation;
    }

    public String folderText() {
        return "Vault: " + session.dataFolder();
    }

    /** Saves document changes that are in no version yet, and locks the vault. */
    public void close() {
        automation.close();
        try {
            documents.close();
        } finally {
            session.close();
        }
    }
}
