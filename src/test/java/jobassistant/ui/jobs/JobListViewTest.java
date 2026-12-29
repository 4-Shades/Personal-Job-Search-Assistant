package jobassistant.ui.jobs;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.stream.IntStream;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.match.Weights;
import jobassistant.testfixtures.JobBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 7 from the Jobs tab: ranking, filters, the marker, match details and corrections. */
@Tag("unit")
@DisplayName("Ranked job list")
class JobListViewTest {

    private final JobsFixture jobs = new JobsFixture();
    private final JobsViewModel model = jobs.model;

    /** Only technologies count, so a job's score is the share of its 20 technologies that I have. */
    @BeforeEach
    void onlyTechnologyCounts() {
        jobs.vault.settings().saveWeights(Weights.of(0, 1, 0, 0, 0));
        jobs.vault.evidence().save(anEvidence().skill("Java").build());
    }

    private void scored(String title, int score, JobBuilder job) {
        List<JobRequirement> technologies = IntStream.range(0, 20).mapToObj(i -> JobRequirement.required(
                RequirementCategory.TECHNOLOGY, i < score / 5 ? "Known" + (char) ('a' + i) : "Other" + (char) ('a' + i)))
                .toList();
        technologies.stream().map(JobRequirement::text).filter(text -> text.startsWith("Known"))
                .forEach(text -> jobs.vault.evidence().save(anEvidence().skill(text).build()));
        jobs.vault.jobs().save(job.title(title).build().withRequirements(technologies, AnalysisState.ANALYZED));
    }

    private List<String> listed() {
        return model.rows().stream().map(JobRow::score).toList();
    }

    private List<String> details() {
        return model.details().stream().map(DetailLine::text).toList();
    }

    private void select(String title) {
        model.selected().set(model.rows().stream().filter(row -> row.title().equals(title)).findFirst().orElseThrow());
    }

    @Nested
    @Tag("SRS-33")
    @DisplayName("ranking and filters")
    class Ranking {

        @BeforeEach
        void threeJobs() {
            scored("Forty", 40, aJob().location("Manila").deadline(LocalDate.of(2027, 1, 10)));
            scored("Eighty-five", 85, aJob().location("Remote").deadline(LocalDate.of(2027, 3, 1)));
            scored("Seventy", 70, aJob());
            jobs.vault.jobs().save(aJob().title("Not analyzed").build());
        }

        @Test
        @DisplayName("Scenario: jobs are listed 85, 70, 40, and those without a score last")
        void ranksByScoreDescending() {
            model.load();

            assertThat(listed()).containsExactly("85.0", "70.0", "40.0", "");
        }

        @Test
        @DisplayName("Scenario: a minimum score of 60 leaves 85 and 70; clearing it shows all again")
        void minimumScore() {
            model.load();

            model.minimumScore().set("60");
            assertThat(listed()).containsExactly("85.0", "70.0");
            assertThat(model.filterMessage().get()).isEqualTo("Showing 2 of 4 jobs.");

            model.clearFilters();
            assertThat(listed()).hasSize(4);
            assertThat(model.filterMessage().get()).isEmpty();
        }

        @Test
        @DisplayName("Scenario: location Manila and deadline before 2027-02-01 leave only the Manila job")
        void locationAndDeadline() {
            model.load();

            model.locationFilter().set("Manila");
            model.deadlineBefore().set("2027-02-01");

            assertThat(model.rows()).extracting(JobRow::title).containsExactly("Forty");
        }

        @Test
        @DisplayName("a filter that cannot be read is said so and not applied")
        void invalidFilter() {
            model.load();

            model.minimumScore().set("high");
            model.deadlineBefore().set("2027-02");

            assertThat(model.rows()).hasSize(4);
            assertThat(model.filterMessage().get()).isEqualTo("The minimum score must be a number from 0 to 100."
                    + " The deadline must be a date such as 2027-01-31.");
        }

        @Test
        @DisplayName("a selected job that stays listed stays selected; a hidden one is not selected")
        void selection() {
            model.load();
            select("Seventy");

            model.minimumScore().set("60");
            assertThat(model.selected().get().title()).isEqualTo("Seventy");
            model.minimumScore().set("80");

            assertThat(model.selected().get()).isNull();
            assertThat(model.details()).isEmpty();
        }

        @Test
        @DisplayName("a pasted job that the filter hides is said to be saved and hidden")
        void pastedJobHidden() {
            model.load();
            model.minimumScore().set("60");
            model.startPaste();
            model.url().set("https://jobs.example.com/1");
            model.description().set("Build things.");

            model.savePasted();

            assertThat(model.message().get()).isEqualTo("Job saved. Your filters hide it.");
        }
    }

    @Test
    @Tag("SRS-26")
    @Tag("SRS-71")
    @DisplayName("jobs are listed at once and scored in the background; only the latest scoring is shown")
    void scoredInBackground() {
        Deque<Runnable> queue = new ArrayDeque<>();
        jobs.scoringExecutor = queue::add;
        scored("One", 50, aJob());
        model.load();
        assertThat(listed()).containsExactly("...");
        assertThat(model.scoring().get()).isTrue();

        jobs.vault.settings().saveWeights(Weights.defaults());
        model.rescore();
        queue.remove().run();
        assertThat(listed()).as("the first scoring is out of date").containsExactly("...");
        queue.remove().run();

        assertThat(model.scoring().get()).isFalse();
        assertThat(listed().getFirst()).isNotEqualTo("50.0").isNotEqualTo("...");
    }

    @Test
    @DisplayName("when scoring fails the jobs stay, the user is told, and it can be tried again")
    void scoringFails() {
        scored("One", 50, aJob());
        jobs.embeddingFails = true;
        model.load();

        assertThat(model.rows()).hasSize(1);
        assertThat(model.scoringFailed().get()).isTrue();
        assertThat(model.scoring().get()).isFalse();

        jobs.embeddingFails = false;
        model.rescore();

        assertThat(model.scoringFailed().get()).isFalse();
        assertThat(listed()).containsExactly("50.0");
    }

    @Nested
    @DisplayName("match details")
    class Details {

        @Test
        @Tag("SRS-32")
        @Tag("V2")
        @DisplayName("Scenario: a missing required certification is prominent although the score is 92")
        void missingRequired() {
            jobs.vault.settings().saveWeights(Weights.of(0, 0.84, 0.16, 0, 0));
            jobs.vault.jobs().save(aJob().title("Developer").minimumYears(0).build().withRequirements(List.of(
                    JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java"),
                    JobRequirement.required(RequirementCategory.QUALIFICATION, "AWS Certified Developer")),
                    AnalysisState.ANALYZED));
            model.load();

            assertThat(listed()).containsExactly("92.0");
            assertThat(model.rows().getFirst().missing()).isEqualTo("Missing required: 1");
            select("Developer");
            assertThat(details()).startsWith("Missing required qualification: AWS Certified Developer",
                    "Score: 92.0 of 100");
        }

        @Test
        @Tag("SRS-69")
        @Tag("SRS-28")
        @Tag("V7")
        @DisplayName("Scenario: each factor shows its value, weight and contribution, and an unstated one is excluded")
        void explainsScore() {
            jobs.vault.settings().saveWeights(Weights.defaults());
            jobs.vault.jobs().save(aJob().title("Zookeeper").build().withRequirements(List.of(
                    JobRequirement.required(RequirementCategory.SKILL, "Cooking"),
                    JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java")), AnalysisState.ANALYZED));
            model.load();
            select("Zookeeper");

            assertThat(details()).containsSubsequence(
                    "Score: 35.7 of 100",
                    "Skills (S): value 0.00 x weight 0.4286 = 0.0 points",
                    "    0 strong, 0 partial, 1 missing",
                    "Technology (T): value 1.00 x weight 0.3571 = 35.7 points",
                    "Experience (E): Excluded: not stated in job",
                    "Projects (P): value 0.00 x weight 0.2143 = 0.0 points",
                    "Career alignment (C): Excluded: you have not set any targets in your profile",
                    "The weights of the other factors are rescaled to total 1.00.",
                    "Required skill: Cooking - Missing",
                    "Required technology: Java - Strong",
                    "    Evidence: Java (Entered by user)",
                    "Work arrangement: Not stated");
        }

        @Test
        @DisplayName("a job that cannot be scored says so")
        void notScorable() {
            jobs.vault.jobs().save(aJob().title("Empty").build().withRequirements(List.of(), AnalysisState.ANALYZED));
            model.load();
            select("Empty");

            assertThat(listed()).containsExactly("Not scorable");
            assertThat(details()).startsWith("Score: Not scorable");
        }
    }

    @Nested
    @Tag("SRS-24")
    @DisplayName("correcting requirements")
    class Correcting {

        private static final JobRequirement JAVASCRIPT =
                JobRequirement.required(RequirementCategory.TECHNOLOGY, "Javascript");

        @BeforeEach
        void analyzedJob() {
            jobs.vault.jobs().save(aJob().title("Developer").build()
                    .withRequirements(List.of(JAVASCRIPT), AnalysisState.ANALYZED));
            model.load();
            select("Developer");
        }

        private RequirementEditor editor() {
            return model.editor();
        }

        private void choose(JobRequirement requirement) {
            editor().choose(model.details().stream().filter(line -> line.requirement().equals(
                    java.util.Optional.of(requirement))).findFirst().orElseThrow());
        }

        @Test
        @DisplayName("Scenario: changing Javascript to Java recalculates the score")
        void change() {
            assertThat(listed()).containsExactly("0.0");
            assertThat(editor().canChange().get()).isFalse();
            choose(JAVASCRIPT);
            assertThat(editor().text().get()).isEqualTo("Javascript");
            assertThat(editor().category().get()).isEqualTo(RequirementCategory.TECHNOLOGY);

            editor().text().set("Java");
            editor().saveChange();

            assertThat(details()).contains("Required technology: Java - Strong").noneMatch(line -> line.contains("script"));
            assertThat(listed()).containsExactly("100.0");
            assertThat(editor().message().get()).isEqualTo("Saved. The score is calculated again.");
        }

        @Test
        @DisplayName("a requirement can be added and removed, and a problem is shown without losing what was typed")
        void addAndRemove() {
            editor().text().set("Java");
            editor().add();
            assertThat(listed()).containsExactly("50.0");

            editor().text().set("JAVA");
            editor().add();
            assertThat(editor().message().get()).isEqualTo("\"JAVA\" is already listed as a technology");
            assertThat(editor().text().get()).isEqualTo("JAVA");

            choose(JAVASCRIPT);
            editor().remove();
            assertThat(listed()).containsExactly("100.0");
            assertThat(editor().text().get()).isEmpty();
        }

        @Test
        @DisplayName("typing is kept when new scores arrive, and cleared when another job is selected")
        void keepsTyping() {
            choose(JAVASCRIPT);
            editor().text().set("Jav");

            jobs.vault.evidence().save(anEvidence().skill("Javascript").build());
            model.rescore();
            assertThat(editor().text().get()).isEqualTo("Jav");
            assertThat(editor().canChange().get()).isTrue();

            jobs.vault.jobs().save(aJob().title("Other").build());
            model.reload();
            select("Other");
            assertThat(editor().text().get()).isEmpty();
            assertThat(editor().canChange().get()).isFalse();
        }

        @Test
        @DisplayName("the years, arrangement and deadline can be corrected, and wrong values are named")
        void stated() {
            assertThat(editor().years().get()).isEmpty();
            editor().years().set("2");
            editor().arrangement().set(WorkArrangement.HYBRID);
            editor().deadline().set("2027-02-01");
            editor().saveStated();
            assertThat(details()).contains("Minimum experience: 2 years", "Work arrangement: Hybrid",
                    "Deadline: 2027-02-01");

            editor().years().set("two");
            editor().saveStated();
            assertThat(editor().message().get())
                    .isEqualTo("Enter the years as a whole number from 0 to 40, or leave them empty");
            editor().years().set("");
            editor().deadline().set("soon");
            editor().saveStated();
            assertThat(editor().message().get())
                    .isEqualTo("Enter the deadline as YYYY-MM-DD, or leave it empty");
            assertThat(details()).contains("Minimum experience: 2 years");
        }
    }
}
