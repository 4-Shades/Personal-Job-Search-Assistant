package jobassistant.app.workflow;

import static jobassistant.app.workflow.WorkflowsFixture.FEED;
import static jobassistant.app.workflow.WorkflowsFixture.rows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import jobassistant.app.analysis.AnalysisOutcome;
import jobassistant.app.document.GenerationOutcome;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.workflow.RunState;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 11, the run failure and retry scenarios; test list 6.9. */
@Tag("SRS-60")
@Tag("SRS-64")
@DisplayName("Workflow runs")
class WorkflowRunTest {

    private final WorkflowsFixture app = new WorkflowsFixture();

    private List<DocumentVersion> documents(Job job) {
        return app.vault.documentVersions().findByJob(job.id());
    }

    private Job stored(Job job) {
        return app.vault.jobs().findById(job.id()).orElseThrow();
    }

    @Test
    @DisplayName("Scenario: a source that answers with a server error gives a run recorded as failed, with time and error, and a notification")
    void failedRunIsRecorded() {
        app.source();
        app.serverError(FEED);

        WorkflowRun run = app.workflows.run(Workflow.DISCOVERY, StartedBy.SCHEDULE);

        assertThat(run.state()).isEqualTo(RunState.FAILED);
        assertThat(run.message()).contains("Example RSS: Failed: the site answered with status 500");
        assertThat(run.endedAt()).isPresent();
        assertThat(app.vault.workflowRuns().latest(10)).containsExactly(run);
        assertThat(app.notified).containsExactly(run);
    }

    @Test
    @Tag("SRS-65")
    @DisplayName("Scenario: retrying a run that saved 5 of 8 jobs saves only the other 3")
    void retryDoesNotResaveStoredJobs() {
        app.source();
        app.http.page(FEED, "application/rss+xml", rows(1, 5) + "NEXT /page2");
        app.serverError("https://feeds.example.com/page2");
        WorkflowRun failed = app.workflows.run(Workflow.DISCOVERY, StartedBy.SCHEDULE);
        List<Job> first = app.vault.jobs().findAll();
        assertThat(failed.hasFailed()).isTrue();
        assertThat(first).hasSize(5);
        app.http.page("https://feeds.example.com/page2", "application/rss+xml", rows(6, 8));

        WorkflowRun again = app.workflows.retry(failed);

        assertThat(again.startedBy()).isEqualTo(StartedBy.RETRY);
        assertThat(again.message()).isEqualTo("3 new jobs");
        assertThat(app.vault.jobs().findAll()).hasSize(8).containsAll(first);
    }

    @Test
    @Tag("SRS-65")
    @DisplayName("an analysis that stops halfway keeps what it did, and its retry asks the model only about the rest")
    void retryAnalysis() {
        app.waitingJob("One");
        app.waitingJob("Two");
        app.modelCallsLeft = 1;

        WorkflowRun failed = app.workflows.run(Workflow.ANALYSIS, StartedBy.SCHEDULE);
        assertThat(failed.message()).isEqualTo("Ollama cannot be reached. Before that: 1 job analyzed.");
        app.modelCallsLeft = 10;
        WorkflowRun again = app.workflows.retry(failed);

        assertThat(again.message()).isEqualTo("1 job analyzed.");
        assertThat(app.analyzed).hasSize(2).doesNotHaveDuplicates();
        assertThat(app.workflows.run(Workflow.ANALYSIS, StartedBy.USER).message()).isEqualTo("No jobs analyzed.");
    }

    @Test
    @Tag("SRS-24")
    @DisplayName("retrying the analysis of one job never replaces requirements that are there by now")
    void retryKeepsCorrections() {
        Job job = app.waitingJob("Tester");
        app.modelCallsLeft = 0;
        assertThat(app.workflows.analyze(job.id(), attempt -> { })).isInstanceOf(AnalysisOutcome.LlmUnavailable.class);
        WorkflowRun failed = app.notified.getFirst();
        assertThat(failed.job()).hasValue(job.id());
        app.modelCallsLeft = 10;
        Job corrected = stored(job).withRequirements(
                List.of(JobRequirement.required(RequirementCategory.SKILL, "Testing")), AnalysisState.ANALYZED);
        app.vault.jobs().save(corrected);

        assertThat(app.workflows.retry(failed).message()).contains("has requirements already");
        assertThat(stored(job)).isEqualTo(corrected);
        assertThat(app.analyzed).isEmpty();
    }

    @Test
    @DisplayName("documents are written only for jobs that score 70 or more, are still open and have none")
    void writesForBestJobs() {
        app.evidence();
        Job good = app.analyzedJob("Java Developer", true);
        Job poor = app.analyzedJob("Clerk", false);
        app.waitingJob("Unread");

        WorkflowRun run = app.workflows.run(Workflow.DOCUMENTS, StartedBy.SCHEDULE);

        assertThat(run.message()).isEqualTo("Documents written for Java Developer at Example Co.");
        assertThat(documents(good)).hasSize(2);
        assertThat(documents(poor)).isEmpty();
        assertThat(app.workflows.run(Workflow.DOCUMENTS, StartedBy.SCHEDULE).message())
                .isEqualTo("No documents written.");
        assertThat(documents(good)).hasSize(2);
    }

    @Test
    @Tag("SRS-65")
    @DisplayName("documents cut off halfway leave nothing, and a second retry writes no second set")
    void retryDocuments() {
        app.evidence();
        Job job = app.analyzedJob("Java Developer", true);
        app.modelCallsLeft = 1;
        assertThat(app.workflows.generate(job.id(), step -> { })).isInstanceOf(GenerationOutcome.LlmUnavailable.class);
        WorkflowRun failed = app.notified.getFirst();
        assertThat(documents(job)).isEmpty();
        app.modelCallsLeft = 10;
        app.clock.advance(Duration.ofMinutes(5));

        app.workflows.retry(failed);
        assertThat(app.workflows.retry(failed).message()).contains("newer documents already");

        assertThat(documents(job)).hasSize(2);
    }

    @Test
    @DisplayName("an unexpected error is recorded and reported, and the user's action still hears of it")
    void unexpected() {
        RunRecorder recorder = app.recorder;

        WorkflowRun run = recorder.record(Workflow.ANALYSIS, StartedBy.SCHEDULE, Optional.empty(), () -> {
            throw new IllegalStateException("Broken");
        });

        assertThat(run.message()).isEqualTo("Unexpected error: Broken");
        assertThat(app.notified).containsExactly(run);
        assertThatThrownBy(() -> app.workflows.retry(run.job().isEmpty()
                ? app.workflows.run(Workflow.ANALYSIS, StartedBy.USER) : run))
                .hasMessage("Only a failed run can be retried");
    }

    @Test
    @Tag("SRS-89")
    @DisplayName("a run that was cut off is marked as failed at the next start, once")
    void interrupted() {
        WorkflowRun cutOff = WorkflowRun.start(Workflow.DISCOVERY, StartedBy.SCHEDULE, Optional.empty(),
                app.clock.instant());
        app.vault.workflowRuns().save(cutOff);

        app.recorder.endInterrupted();
        app.recorder.endInterrupted();

        assertThat(app.notified).singleElement().satisfies(run -> {
            assertThat(run.id()).isEqualTo(cutOff.id());
            assertThat(run.message()).isEqualTo(RunRecorder.INTERRUPTED);
        });
    }
}
