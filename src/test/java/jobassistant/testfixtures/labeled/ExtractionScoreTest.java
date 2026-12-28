package jobassistant.testfixtures.labeled;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import jobassistant.infra.llm.ExtractedJobRequirements;
import jobassistant.domain.job.WorkArrangement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
@DisplayName("Extraction score")
class ExtractionScoreTest {

    private static final JobLabels LABELS = new JobLabels(
            List.of("REST API design|REST API"),
            List.of("Java", "Spring Boot", "SQL"),
            List.of(),
            List.of("Docker"),
            List.of("Bachelor's degree|Computer Science"),
            List.of(),
            2, "HYBRID", "2027-01-31");

    private static ExtractedJobRequirements extracted(List<String> skills, List<String> technologies,
            List<String> preferredTechnologies, int years, String deadline) {
        return new ExtractedJobRequirements(skills, technologies, List.of(), preferredTechnologies,
                List.of("BS Computer Science"), List.of(), years, WorkArrangement.HYBRID, deadline);
    }

    @Test
    @DisplayName("a perfect extraction scores full marks")
    void perfect() {
        var score = ExtractionScore.of(LABELS, extracted(
                List.of("REST API design"), List.of("Java", "Spring Boot", "SQL"), List.of("Docker"), 2, "2027-01-31"));

        assertThat(score.requiredFound()).isEqualTo(4);
        assertThat(score.requiredFoundStrict()).isEqualTo(4);
        assertThat(score.missedRequired()).isEmpty();
        assertThat(score.preferredFound()).isEqualTo(1);
        assertThat(score.qualificationsFound()).isEqualTo(1);
        assertThat(score.extras()).isEmpty();
        assertThat(score.yearsCorrect()).isTrue();
        assertThat(score.arrangementCorrect()).isTrue();
        assertThat(score.deadlineCorrect()).isTrue();
    }

    @Test
    @DisplayName("an item in the wrong required list counts for recall but not strict recall")
    void wrongBucket() {
        var score = ExtractionScore.of(LABELS, extracted(
                List.of("REST API design", "SQL"), List.of("Java", "Spring Boot"), List.of(), 2, "2027-01-31"));

        assertThat(score.requiredFound()).isEqualTo(4);
        assertThat(score.requiredFoundStrict()).isEqualTo(3);
    }

    @Test
    @DisplayName("a required item listed only as preferred is a miss, and is counted as such")
    void requiredListedAsPreferred() {
        var score = ExtractionScore.of(LABELS, extracted(
                List.of("REST API design"), List.of("Java", "Spring Boot"), List.of("SQL", "Docker"), 2, "2027-01-31"));

        assertThat(score.requiredFound()).isEqualTo(3);
        assertThat(score.missedRequired()).containsExactly("SQL");
        assertThat(score.requiredFoundOnlyAsPreferred()).isEqualTo(1);
    }

    @Test
    @DisplayName("required items that match no label are extras")
    void extras() {
        var score = ExtractionScore.of(LABELS, extracted(
                List.of("REST API design", "teamwork"), List.of("Java", "Spring Boot", "SQL", "Slack"),
                List.of(), 2, "2027-01-31"));

        assertThat(score.extras()).containsExactly("teamwork", "Slack");
    }

    @Test
    @DisplayName("wrong years and deadline are reported")
    void wrongScalars() {
        var score = ExtractionScore.of(LABELS, extracted(
                List.of(), List.of(), List.of(), -1, "NOT_STATED"));

        assertThat(score.yearsCorrect()).isFalse();
        assertThat(score.deadlineCorrect()).isFalse();
        assertThat(score.requiredFound()).isZero();
    }

    @Test
    @DisplayName("a failed extraction misses every required label")
    void failed() {
        var score = ExtractionScore.failed(LABELS);

        assertThat(score.requiredLabels()).isEqualTo(4);
        assertThat(score.requiredFound()).isZero();
        assertThat(score.missedRequired()).containsExactly("REST API design", "Java", "Spring Boot", "SQL");
    }
}
