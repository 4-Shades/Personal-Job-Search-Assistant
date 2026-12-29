package jobassistant.domain.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Set;
import jobassistant.domain.job.WorkArrangement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** SRS-30: the roles, locations and work arrangements the candidate is looking for. */
@Tag("unit")
@Tag("SRS-30")
@DisplayName("Job targets")
class JobTargetsTest {

    @Test
    @DisplayName("none has no roles, locations or arrangements")
    void none() {
        assertThat(JobTargets.none().roles()).isEmpty();
        assertThat(JobTargets.none().locations()).isEmpty();
        assertThat(JobTargets.none().arrangements()).isEmpty();
    }

    @Test
    @DisplayName("entries are trimmed, blanks are dropped, and the order is kept")
    void cleansEntries() {
        JobTargets targets = new JobTargets(List.of("  Java Developer ", "", "Backend Engineer"),
                List.of(" Manila", "   "), Set.of());

        assertThat(targets.roles()).containsExactly("Java Developer", "Backend Engineer");
        assertThat(targets.locations()).containsExactly("Manila");
    }

    @Test
    @DisplayName("a repeated entry is kept once, whatever its case")
    void dropsRepeats() {
        JobTargets targets = new JobTargets(List.of("Java Developer", "java developer"), List.of(), Set.of());

        assertThat(targets.roles()).containsExactly("Java Developer");
    }

    @Test
    @DisplayName("arrangements are kept in a fixed order")
    void arrangementOrder() {
        JobTargets targets = new JobTargets(List.of(), List.of(),
                Set.of(WorkArrangement.REMOTE, WorkArrangement.ONSITE));

        assertThat(targets.arrangements()).containsExactly(WorkArrangement.ONSITE, WorkArrangement.REMOTE);
    }

    @Test
    @DisplayName("\"not stated\" is not a target")
    void notStatedIsRefused() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new JobTargets(List.of(), List.of(), Set.of(WorkArrangement.NOT_STATED)))
                .withMessage("\"Not stated\" cannot be a target work arrangement");
    }

    @Test
    @DisplayName("an entry longer than 200 characters is refused")
    void tooLong() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new JobTargets(List.of("x".repeat(201)), List.of(), Set.of()))
                .withMessage("A target role must have at most 200 characters");
    }

    @Test
    @DisplayName("the lists cannot be changed from outside")
    void immutable() {
        JobTargets targets = new JobTargets(new java.util.ArrayList<>(List.of("Java Developer")), List.of(), Set.of());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> targets.roles().add("Other"))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
