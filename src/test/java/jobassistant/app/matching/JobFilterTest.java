package jobassistant.app.matching;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Optional;
import java.util.OptionalDouble;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.WorkArrangement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
@Tag("SRS-33")
@DisplayName("Job filter")
class JobFilterTest {

    private static final Job JOB = aJob().location("Makati, Metro Manila").deadline(LocalDate.of(2027, 2, 1)).build();

    private static JobFilter filter(double minimum, String location, LocalDate before) {
        return new JobFilter(minimum < 0 ? OptionalDouble.empty() : OptionalDouble.of(minimum), location,
                Optional.ofNullable(before));
    }

    @Test
    @DisplayName("the minimum score is compared with the score as shown; an unscored job has none")
    void score() {
        assertThat(filter(60, "", null).accepts(JOB, OptionalDouble.of(59.96))).isTrue();
        assertThat(filter(60, "", null).accepts(JOB, OptionalDouble.of(59.94))).isFalse();
        assertThat(filter(60, "", null).accepts(JOB, OptionalDouble.empty())).isFalse();
        assertThat(JobFilter.none().accepts(JOB, OptionalDouble.empty())).isTrue();
    }

    @Test
    @DisplayName("the location is part of the job's location, ignoring case; \"remote\" also finds remote jobs")
    void location() {
        assertThat(filter(-1, " manila ", null).accepts(JOB, OptionalDouble.empty())).isTrue();
        assertThat(filter(-1, "Cebu", null).accepts(JOB, OptionalDouble.empty())).isFalse();
        Job remote = aJob().arrangement(WorkArrangement.REMOTE).build();
        assertThat(filter(-1, "Remote", null).accepts(remote, OptionalDouble.empty())).isTrue();
        assertThat(filter(-1, "Manila", null).accepts(remote, OptionalDouble.empty())).isFalse();
    }

    @Test
    @DisplayName("the deadline must be before the date; a job that states none is left out")
    void deadline() {
        assertThat(filter(-1, "", LocalDate.of(2027, 2, 2)).accepts(JOB, OptionalDouble.empty())).isTrue();
        assertThat(filter(-1, "", LocalDate.of(2027, 2, 1)).accepts(JOB, OptionalDouble.empty())).isFalse();
        assertThat(filter(-1, "", LocalDate.of(2027, 2, 2)).accepts(aJob().build(), OptionalDouble.empty())).isFalse();
    }
}
