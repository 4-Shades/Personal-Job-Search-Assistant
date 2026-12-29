package jobassistant.domain.job;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
@Tag("SRS-21")
@DisplayName("Job analysis")
class JobAnalysisTest {

    private static final JobRequirement JAVA = JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java");

    private static JobAnalysis analysis(LocalDate deadline, JobRequirement... requirements) {
        return new JobAnalysis(WorkArrangement.REMOTE, OptionalInt.of(3), Optional.ofNullable(deadline),
                List.of(requirements));
    }

    @Test
    @DisplayName("a requirement listed twice, in any case, is kept once")
    void dropsRepeats() {
        assertThat(analysis(null, JAVA, JobRequirement.required(RequirementCategory.TECHNOLOGY, "JAVA"))
                .requirements()).containsExactly(JAVA);
    }

    @Test
    @DisplayName("a requirement listed as both preferred and required is required")
    void requiredWins() {
        assertThat(analysis(null, JobRequirement.preferred(RequirementCategory.TECHNOLOGY, "java"), JAVA)
                .requirements()).containsExactly(JAVA);
    }

    @Test
    @DisplayName("a job takes the analysis, and becomes Analyzed")
    void appliedToJob() {
        Job job = aJob().build().analyzed(analysis(LocalDate.of(2027, 1, 31), JAVA));

        assertThat(job.analysisState()).isEqualTo(AnalysisState.ANALYZED);
        assertThat(job.requirements()).containsExactly(JAVA);
        assertThat(job.arrangement()).isEqualTo(WorkArrangement.REMOTE);
        assertThat(job.minimumYears()).hasValue(3);
        assertThat(job.deadline()).contains(LocalDate.of(2027, 1, 31));
    }

    @Test
    @DisplayName("a deadline the user or the source stated is not replaced by the model's")
    void statedDeadlineWins() {
        LocalDate stated = LocalDate.of(2027, 2, 15);

        assertThat(aJob().deadline(stated).build().analyzed(analysis(LocalDate.of(2027, 1, 31))).deadline())
                .contains(stated);
    }

    @Test
    @DisplayName("years outside 0 to 40 are refused")
    void yearsInRange() {
        assertThatThrownBy(() -> new JobAnalysis(WorkArrangement.NOT_STATED, OptionalInt.of(-1), Optional.empty(),
                List.of())).isInstanceOf(IllegalArgumentException.class);
    }
}
