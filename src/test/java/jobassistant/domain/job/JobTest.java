package jobassistant.domain.job;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The job record that repositories store. Normalization and deduplication have their own tests. */
@Tag("unit")
@Tag("SRS-17")
@DisplayName("Job")
class JobTest {

    private static final JobRequirement JAVA = JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java");

    @Test
    @DisplayName("holds the SRS-17 fields: title, company, location, URL, description, source, date found, deadline")
    void holdsNormalizedFields() {
        Instant found = Instant.parse("2026-12-20T08:00:00Z");
        Job job = Job.builder()
                .source("Pasted").title("Backend Developer").company("Acme Corp").location("Manila")
                .url(URI.create("https://jobs.example.com/1")).description("Build APIs.")
                .discoveredAt(found).deadline(LocalDate.of(2027, 1, 10)).build();

        assertThat(job.title()).hasValue("Backend Developer");
        assertThat(job.company()).hasValue("Acme Corp");
        assertThat(job.location()).hasValue("Manila");
        assertThat(job.url()).hasValue(URI.create("https://jobs.example.com/1"));
        assertThat(job.description()).isEqualTo("Build APIs.");
        assertThat(job.source()).isEqualTo("Pasted");
        assertThat(job.discoveredAt()).isEqualTo(found);
        assertThat(job.deadline()).hasValue(LocalDate.of(2027, 1, 10));
    }

    @Test
    @Tag("SRS-22")
    @DisplayName("values the job does not state are recorded as not stated")
    void unstatedValuesAreNotStated() {
        Job job = aJob().build();

        assertThat(job.location()).isEmpty();
        assertThat(job.url()).isEmpty();
        assertThat(job.deadline()).isEmpty();
        assertThat(job.minimumYears()).isEmpty();
        assertThat(job.arrangement()).isEqualTo(WorkArrangement.NOT_STATED);
        assertThat(job.analysisState()).isEqualTo(AnalysisState.NOT_ANALYZED);
    }

    @Test
    @DisplayName("text is trimmed, a blank title or company is not stated, and a blank description is refused")
    void textIsChecked() {
        assertThat(aJob().company("  Acme Corp ").build().company()).hasValue("Acme Corp");
        assertThat(aJob().company(" ").title("").build().company()).isEmpty();
        assertThatThrownBy(() -> aJob().description(" ").build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The description must not be blank");
    }

    @Test
    @Tag("SRS-19")
    @DisplayName("filling from another job takes only what this job does not state")
    void filledFrom() {
        Job kept = aJob().url("https://a.example/1").build();
        Job other = aJob().url("https://b.example/9").location("Manila").deadline(LocalDate.of(2027, 1, 31))
                .arrangement(WorkArrangement.REMOTE).minimumYears(3).description("Other text.").build();

        Job filled = kept.filledFrom(other);

        assertThat(filled.id()).isEqualTo(kept.id());
        assertThat(filled.url()).isEqualTo(kept.url());
        assertThat(filled.description()).isEqualTo(kept.description());
        assertThat(filled.location()).hasValue("Manila");
        assertThat(filled.deadline()).hasValue(LocalDate.of(2027, 1, 31));
        assertThat(filled.arrangement()).isEqualTo(WorkArrangement.REMOTE);
        assertThat(filled.minimumYears()).hasValue(3);
    }

    @ParameterizedTest(name = "refuses {0}")
    @DisplayName("minimum years of experience must be 0 to 40")
    @ValueSource(ints = {-1, 41})
    void yearsInRange(int years) {
        assertThatThrownBy(() -> aJob().minimumYears(years).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a requirement listed twice is refused")
    void noDuplicateRequirements() {
        assertThatThrownBy(() -> aJob().requirements(List.of(JAVA, JAVA)).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The requirement \"Java\" is listed twice");
    }

    @Test
    @DisplayName("the same text may be both required and preferred, or in two categories")
    void sameTextDifferentPlace() {
        Job job = aJob().requirements(List.of(JAVA,
                JobRequirement.preferred(RequirementCategory.TECHNOLOGY, "Java"),
                JobRequirement.required(RequirementCategory.SKILL, "Java"))).build();

        assertThat(job.requirements()).hasSize(3);
    }

    @Test
    @DisplayName("new requirements give a new job with the same identity")
    void withRequirements() {
        Job job = aJob().build();

        Job analyzed = job.withRequirements(List.of(JAVA), AnalysisState.ANALYZED);

        assertThat(analyzed.id()).isEqualTo(job.id());
        assertThat(analyzed.requirements()).containsExactly(JAVA);
        assertThat(analyzed.analysisState()).isEqualTo(AnalysisState.ANALYZED);
        assertThat(job.requirements()).isEmpty();
    }

    @Test
    @DisplayName("a requirement's text is trimmed and must not be blank")
    void requirementText() {
        assertThat(JobRequirement.required(RequirementCategory.SKILL, " Figma ").text()).isEqualTo("Figma");
        assertThatThrownBy(() -> JobRequirement.required(RequirementCategory.SKILL, ""))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
