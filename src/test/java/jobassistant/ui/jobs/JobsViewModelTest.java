package jobassistant.ui.jobs;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.app.port.RequirementReader.Reply;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.JobAnalysis;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.testfixtures.JobBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 5 from the Jobs tab: paste, duplicate and possible duplicate (SRS-13, SRS-17 to SRS-19). */
@Tag("unit")
@Tag("SRS-13")
@DisplayName("Jobs view model")
class JobsViewModelTest {

    private final JobsFixture jobs = new JobsFixture();
    private final JobsViewModel model = jobs.model;

    private List<String> details() {
        return model.details().stream().map(DetailLine::text).toList();
    }

    private void paste(String url, String title, String company, String location) {
        model.startPaste();
        model.url().set(url);
        model.description().set("Build REST APIs in Java.");
        model.title().set(title);
        model.company().set(company);
        model.location().set(location);
        model.savePasted();
    }

    @Test
    @Tag("SRS-17")
    @Tag("SRS-22")
    @DisplayName("Scenario: adding a job by pasting: it is listed with source Manual, found today, unstated values marked")
    void pasteAJob() {
        model.load();

        paste("https://jobs.example.com/123", "", "", "");

        assertThat(model.rows()).hasSize(1);
        JobRow row = model.rows().getFirst();
        assertThat(row.title()).isEqualTo("Not stated");
        assertThat(row.company()).isEqualTo("Not stated");
        assertThat(row.location()).isEqualTo("Not stated");
        assertThat(row.deadline()).isEqualTo("Not stated");
        assertThat(row.source()).isEqualTo("Manual");
        assertThat(row.found()).isEqualTo("2026-12-30");
        assertThat(row.url()).isEqualTo("https://jobs.example.com/123");
        assertThat(model.selected().get()).isEqualTo(row);
        assertThat(model.message().get()).isEqualTo("Job saved.");
        assertThat(model.pasting().get()).isFalse();
        assertThat(model.url().get()).isEmpty();
    }

    @Test
    @Tag("SRS-18")
    @Tag("V3")
    @DisplayName("Scenario: the same URL is not duplicated: no new job, and the existing job is shown")
    void sameUrlShowsExisting() {
        paste("https://jobs.example.com/123", "Java Developer", "Acme Corp", "Manila");
        JobRow existing = model.rows().getFirst();
        model.selected().set(null);

        paste("https://jobs.example.com/123/", "", "", "");

        assertThat(model.rows()).hasSize(1);
        assertThat(model.selected().get()).isEqualTo(existing);
        assertThat(model.message().get()).isEqualTo(
                "This job is already saved: Java Developer at Acme Corp, found 2026-12-30. No new job was created.");
        assertThat(model.pasting().get()).isTrue();
    }

    @Test
    @Tag("SRS-19")
    @DisplayName("Scenario: same company, position and location: a second job is created and flagged")
    void possibleDuplicateIsFlagged() {
        paste("https://a.example/1", "Java Developer", "Acme Corp", "Manila");

        paste("https://b.example/9", "Java Developer", "Acme Corp", "Manila");

        assertThat(model.rows()).hasSize(2);
        JobRow second = model.selected().get();
        assertThat(second.url()).isEqualTo("https://b.example/9");
        assertThat(second.flag()).isEqualTo("Possible duplicate of Java Developer at Acme Corp, found 2026-12-30");
        assertThat(model.message().get()).isEqualTo("Job saved. It may be a duplicate of Java Developer at Acme Corp,"
                + " found 2026-12-30. Choose \"Not a duplicate\" or \"Merge\" below.");
        assertThat(model.canResolve().get()).isTrue();
        assertThat(model.rows().getFirst().flag()).isEmpty();
    }

    @Test
    @Tag("SRS-19")
    @DisplayName("\"Not a duplicate\" clears the flag and keeps both jobs")
    void notDuplicate() {
        paste("https://a.example/1", "Java Developer", "Acme Corp", "Manila");
        paste("https://b.example/9", "Java Developer", "Acme Corp", "Manila");

        model.notDuplicate();

        assertThat(model.rows()).hasSize(2).allSatisfy(row -> assertThat(row.flag()).isEmpty());
        assertThat(model.canResolve().get()).isFalse();
        assertThat(model.message().get()).isEqualTo("Kept both jobs.");
    }

    @Test
    @Tag("SRS-19")
    @DisplayName("\"Merge\" keeps the earlier job and selects it")
    void merge() {
        paste("https://a.example/1", "Java Developer", "Acme Corp", "Manila");
        paste("https://b.example/9", "Java Developer", "Acme Corp", "Manila");

        model.merge();

        assertThat(model.rows()).hasSize(1);
        assertThat(model.selected().get().url()).isEqualTo("https://a.example/1");
        assertThat(model.message().get()).isEqualTo("Merged into Java Developer at Acme Corp, found 2026-12-30.");
    }

    @Test
    @DisplayName("an invalid paste keeps what was typed and says what to fix")
    void invalidPaste() {
        paste("jobs.example.com/1", "Java Developer", "", "");

        assertThat(model.rows()).isEmpty();
        assertThat(model.message().get()).isEqualTo("Enter the job's web address, starting with http:// or https://");
        assertThat(model.url().get()).isEqualTo("jobs.example.com/1");
        assertThat(model.pasting().get()).isTrue();
    }

    @Test
    @DisplayName("loading lists stored jobs with their flags, and cancelling a paste clears the form")
    void loadAndCancel() {
        jobs.vault.jobs().save(aJob().title("Java Developer").company("Acme Corp").location("Manila").build());

        model.load();
        model.startPaste();
        model.url().set("https://jobs.example.com/1");
        model.cancelPaste();

        assertThat(model.rows()).hasSize(1);
        assertThat(model.pasting().get()).isFalse();
        assertThat(model.url().get()).isEmpty();
    }

    @Nested
    @DisplayName("analyzing the selected job")
    class Analyzing {

        private static final JobAnalysis ANALYSIS = new JobAnalysis(WorkArrangement.HYBRID, OptionalInt.of(2),
                Optional.empty(), List.of(
                        JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java 17"),
                        JobRequirement.preferred(RequirementCategory.SKILL, "Mentoring"),
                        JobRequirement.required(RequirementCategory.QUALIFICATION, "BS Computer Science")));

        private void pasteAcme() {
            paste("https://a.example/1", "Java Developer", "Acme Corp", "Manila");
        }

        @Test
        @Tag("SRS-21")
        @Tag("SRS-22")
        @DisplayName("shows the typed requirements, with what the job does not state marked")
        void showsRequirements() {
            pasteAcme();
            assertThat(model.selected().get().analysis()).isEqualTo("Not analyzed");
            assertThat(details()).isEmpty();
            jobs.reader = (endpoint, description, attempt) -> new Reply.Valid(ANALYSIS, true, false);

            model.analyze();

            JobRow row = model.selected().get();
            assertThat(row.analysis()).isEqualTo("Analyzed");
            assertThat(details()).startsWith("Missing required technology: Java 17",
                    "Missing required qualification: BS Computer Science").endsWith(
                    "Required technology: Java 17 - Missing",
                    "Required qualification: BS Computer Science - Missing",
                    "Preferred skill: Mentoring - Missing",
                    "Minimum experience: 2 years",
                    "Work arrangement: Hybrid",
                    "Deadline: Not stated");
            assertThat(model.analysisMessage().get())
                    .isEqualTo("Analyzed Java Developer at Acme Corp, found 2026-12-30: 3 requirements.");
            assertThat(model.analyzing().get()).isFalse();
        }

        @Test
        @Tag("SRS-70")
        @Tag("SRS-71")
        @DisplayName("runs in the background and shows which attempt it is on, while the tab stays usable")
        void progress() {
            pasteAcme();
            Deque<Runnable> queue = new ArrayDeque<>();
            jobs.background = queue::add;
            List<String> progress = new ArrayList<>();
            jobs.reader = (endpoint, description, attempt) -> {
                progress.add(model.analysisMessage().get());
                return attempt == 1 ? new Reply.Invalid(List.of("empty output")) : new Reply.Valid(ANALYSIS, true, false);
            };

            model.analyze();

            assertThat(model.analyzing().get()).isTrue();
            assertThat(model.canAnalyze().get()).isFalse();
            assertThat(model.analysisMessage().get()).startsWith("Analyzing Java Developer at Acme Corp");
            model.analyze();
            assertThat(queue).as("one analysis at a time").hasSize(1);
            paste("https://b.example/2", "QA Engineer", "Other Co", "Cebu");
            JobRow chosenMeanwhile = model.selected().get();

            queue.remove().run();

            assertThat(progress.get(0)).contains("attempt 1 of 3", "can take over a minute");
            assertThat(progress.get(1)).contains("attempt 2 of 3");
            assertThat(model.analyzing().get()).isFalse();
            assertThat(model.rows().getFirst().analysis()).isEqualTo("Analyzed");
            assertThat(model.selected().get().job().id()).as("the selection is not taken away")
                    .isEqualTo(chosenMeanwhile.job().id());
        }

        @Test
        @Tag("SRS-23")
        @DisplayName("three invalid answers flag the job for manual review")
        void needsReview() {
            pasteAcme();
            jobs.reader = (endpoint, description, attempt) -> new Reply.Invalid(List.of("empty output"));

            model.analyze();

            assertThat(model.selected().get().analysis()).isEqualTo("Needs review");
            assertThat(details()).isEmpty();
            assertThat(model.analysisMessage().get()).isEqualTo("The model gave no usable answer in 3 attempts."
                    + " The job is flagged for manual review and no requirements were saved.");
        }

        @Test
        @Tag("SRS-3")
        @DisplayName("Ollama down: the message says what to do and the job stays not analyzed")
        void ollamaDown() {
            pasteAcme();
            jobs.reader = (endpoint, description, attempt) -> {
                throw new LlmUnavailableException("Start Ollama, then analyze the job again.", null);
            };

            model.analyze();

            assertThat(model.analysisMessage().get()).isEqualTo("Start Ollama, then analyze the job again.");
            assertThat(model.selected().get().analysis()).isEqualTo("Not analyzed");
            assertThat(model.canAnalyze().get()).isTrue();
        }

        @Test
        @DisplayName("an unexpected failure is reported and the button works again")
        void unexpectedFailure() {
            pasteAcme();
            jobs.reader = (endpoint, description, attempt) -> {
                throw new IllegalStateException("secret detail");
            };

            model.analyze();

            assertThat(model.analysisMessage().get()).isEqualTo("The analysis failed. The job was not changed.");
            assertThat(model.canAnalyze().get()).isTrue();
        }

        @Test
        @DisplayName("a description read only in part is said so")
        void partlyRead() {
            pasteAcme();
            jobs.reader = (endpoint, description, attempt) -> new Reply.Valid(ANALYSIS, false, false);

            model.analyze();

            assertThat(model.analysisMessage().get())
                    .endsWith("The description is very long, so only its beginning was read.");
        }

        @Test
        @Tag("SRS-25")
        @DisplayName("the user is told when text addressed to an AI was left out")
        void instructionsLeftOut() {
            pasteAcme();
            jobs.reader = (endpoint, description, attempt) -> new Reply.Valid(ANALYSIS, true, true);

            model.analyze();

            assertThat(model.analysisMessage().get())
                    .endsWith("Text that looks like instructions to an AI was left out. Check the description.");
        }

        @Test
        @Tag("SRS-24")
        @DisplayName("analyzing again asks first, because it replaces the user's corrections")
        void analyzingAgainAsksFirst() {
            pasteAcme();
            jobs.reader = (endpoint, description, attempt) -> new Reply.Valid(ANALYSIS, true, false);
            model.analyze();
            List<Integer> calls = new ArrayList<>();
            jobs.reader = (endpoint, description, attempt) -> {
                calls.add(attempt);
                return new Reply.Valid(ANALYSIS, true, false);
            };

            model.analyze();
            assertThat(model.replacePending().get()).isTrue();
            model.cancelReplace();
            assertThat(model.replacePending().get()).isFalse();
            assertThat(calls).isEmpty();

            model.analyze();
            model.confirmReplace();
            assertThat(calls).hasSize(1);
            assertThat(model.replacePending().get()).isFalse();
        }

        @Test
        @DisplayName("nothing selected: nothing to analyze")
        void nothingSelected() {
            model.load();

            assertThat(model.canAnalyze().get()).isFalse();
            model.analyze();
            assertThat(model.analyzing().get()).isFalse();
        }
    }

    @Nested
    @Tag("SRS-31")
    @DisplayName("the evidence behind each requirement")
    class Evidence {

        private void analyzed(String title, String technology) {
            jobs.vault.jobs().save(JobBuilder.aJob().title(title).build().analyzed(new JobAnalysis(WorkArrangement.NOT_STATED,
                    OptionalInt.empty(), Optional.empty(),
                    List.of(JobRequirement.required(RequirementCategory.TECHNOLOGY, technology)))));
        }

        private void select(String title) {
            model.selected().set(model.rows().stream().filter(row -> row.title().equals(title)).findFirst()
                    .orElseThrow());
        }

        @Test
        @Tag("SRS-27")
        @DisplayName("is shown with its strength and source; unconfirmed evidence is shown but does not count")
        void shown() {
            jobs.vault.evidence().save(anEvidence().skill("Docker").build());
            jobs.vault.evidence().save(anEvidence().inferred().skill("Docker Compose").fromDocument("resume.pdf").build());
            analyzed("One", "Docker");
            analyzed("Two", "Docker Compose");
            model.load();

            select("One");
            assertThat(details()).containsSequence("Required technology: Docker - Strong",
                    "    Evidence: Docker (Entered by user)",
                    "    Unconfirmed: Docker Compose (resume.pdf). Confirm it in the knowledge base to count it.");

            select("Two");
            assertThat(details()).containsSequence("Required technology: Docker Compose - Missing",
                    "    Unconfirmed: Docker Compose (resume.pdf). Confirm it in the knowledge base to count it.");
        }

        @Test
        @Tag("SRS-11")
        @DisplayName("follows a change in the knowledge base at once")
        void followsChanges() {
            EvidenceItem docker = anEvidence().skill("Docker").build();
            jobs.vault.evidence().save(docker);
            analyzed("One", "Docker");
            model.load();
            select("One");
            assertThat(details()).contains("Required technology: Docker - Strong");

            jobs.vault.evidence().delete(docker.id());
            model.rescore();

            assertThat(details()).contains("Required technology: Docker - Missing");
        }
    }
}
