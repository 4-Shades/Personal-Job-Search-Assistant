package jobassistant.domain.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
@Tag("SRS-20")
@DisplayName("Schedule")
class ScheduleTest {

    private static final Instant SIX = Instant.parse("2027-01-05T06:00:00Z");
    private final Schedule sixHours = new Schedule(true, Duration.ofHours(6));

    @Test
    @DisplayName("a run every 6 hours, last at 06:00, is due at 12:00 and not before")
    void due() {
        Instant noon = Instant.parse("2027-01-05T12:00:00Z");
        assertThat(sixHours.isDue(Optional.of(SIX), noon.minusNanos(1))).isFalse();
        assertThat(sixHours.next(Optional.of(SIX), noon.minusSeconds(60))).hasValue(noon);
        assertThat(sixHours.isDue(Optional.of(SIX), noon)).isTrue();
        assertThat(sixHours.next(Optional.of(SIX), noon.plusSeconds(60))).hasValue(noon.plusSeconds(60));
    }

    @Test
    @DisplayName("switched on without any run it is due at once, and switched off never")
    void onAndOff() {
        assertThat(sixHours.isDue(Optional.empty(), SIX)).isTrue();
        assertThat(Schedule.off().isDue(Optional.empty(), SIX)).isFalse();
        assertThat(Schedule.off().next(Optional.empty(), SIX)).isEmpty();
    }

    @Test
    @DisplayName("a last run in the future, from a wrong clock, does not stop the schedule")
    void wrongClock() {
        assertThat(sixHours.isDue(Optional.of(SIX.plus(Duration.ofDays(400))), SIX)).isTrue();
    }

    @Test
    @DisplayName("less than 5 minutes or more than 7 days is refused")
    void limits() {
        assertThatThrownBy(() -> new Schedule(true, Duration.ofMinutes(4))).hasMessage(Schedule.INTERVAL_MESSAGE);
        assertThatThrownBy(() -> new Schedule(true, Duration.ofDays(8))).hasMessage(Schedule.INTERVAL_MESSAGE);
    }
}
