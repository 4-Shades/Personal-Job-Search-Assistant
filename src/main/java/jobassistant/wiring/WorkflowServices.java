package jobassistant.wiring;

import java.time.Clock;
import jobassistant.app.analysis.AnalyzeJob;
import jobassistant.app.discovery.DiscoverJobs;
import jobassistant.app.document.GenerateDocuments;
import jobassistant.app.document.ManageDocuments;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.app.matching.ScoreJobs;
import jobassistant.app.port.Notifier;
import jobassistant.app.port.VaultSession;
import jobassistant.app.workflow.ModelTurn;
import jobassistant.app.workflow.RunRecorder;
import jobassistant.app.workflow.Scheduler;
import jobassistant.app.workflow.Workflows;
import jobassistant.infra.index.InMemoryEvidenceIndex;

/**
 * The workflows over an open vault, and the use cases they share with the interface. The window and
 * the headless run both use this, so that they do the same work.
 */
public record WorkflowServices(JobIntake intake, MatchEvidence matching, ScoreJobs scoring, ManageDocuments versions,
        RunRecorder recorder, Workflows workflows, Scheduler scheduler) {

    public static WorkflowServices over(VaultSession session, Notifier notifier, Clock clock,
            DiscoveryAdapters discovery, AnalysisAdapters analysis, MatchingAdapters matching) {
        JobIntake intake = new JobIntake(session.transactions(), session.jobs(), session.duplicates(), clock);
        MatchEvidence evidence = new MatchEvidence(session.transactions(), session.evidence(),
                new InMemoryEvidenceIndex(matching.model()));
        ScoreJobs scoring = new ScoreJobs(session.transactions(), session.jobs(), evidence, session.profile(),
                session.targets(), session.settings(), clock);
        ManageDocuments versions = new ManageDocuments(session.transactions(), session.documentVersions(),
                session.jobs(), session.evidence(), session.profile(), analysis.technologies(), clock);
        RunRecorder recorder = new RunRecorder(session.transactions(), session.workflowRuns(), notifier, clock);
        Workflows workflows = new Workflows(recorder,
                new DiscoverJobs(session.transactions(), session.sources(), discovery.readers(), discovery.http(), intake,
                        clock, discovery.sleeper()),
                new AnalyzeJob(session.transactions(), session.jobs(), session.settings(), analysis.reader()),
                new GenerateDocuments(session.transactions(), session.jobs(), session.settings(), evidence, versions,
                        analysis.writer()),
                scoring, session.transactions(), session.jobs(), session.documentVersions(),
                new ModelTurn(analysis.executor()), clock);
        Scheduler scheduler = new Scheduler(session.transactions(), session.settings(), session.workflowRuns(),
                workflows, clock);
        return new WorkflowServices(intake, evidence, scoring, versions, recorder, workflows, scheduler);
    }
}
