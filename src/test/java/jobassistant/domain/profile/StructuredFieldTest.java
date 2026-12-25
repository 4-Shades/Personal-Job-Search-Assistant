package jobassistant.domain.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.YearMonth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The structured fields of SRS-12 check their own values. */
@Tag("unit")
@Tag("SRS-12")
@DisplayName("Structured fields")
class StructuredFieldTest {

    private static final YearMonth JUNE_2025 = YearMonth.of(2025, 6);
    private static final YearMonth MARCH_2026 = YearMonth.of(2026, 3);

    @Test
    @DisplayName("an ongoing employment has no end")
    void ongoingHasNoEnd() {
        Employment job = Employment.ongoing("Acme Corp", "Developer", JUNE_2025);

        assertThat(job.end()).isEmpty();
        assertThat(job.isOngoing()).isTrue();
    }

    @Test
    @DisplayName("text values are trimmed")
    void textIsTrimmed() {
        Employment job = Employment.between("  Acme Corp ", " Junior Developer", JUNE_2025, MARCH_2026);

        assertThat(job.employer()).isEqualTo("Acme Corp");
        assertThat(job.title()).isEqualTo("Junior Developer");
    }

    @Test
    @DisplayName("a blank employer is rejected")
    void blankEmployerRejected() {
        assertThatThrownBy(() -> Employment.ongoing(" ", "Developer", JUNE_2025))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The employer must not be blank");
    }

    @Test
    @DisplayName("an end before the start is rejected")
    void endBeforeStartRejected() {
        assertThatThrownBy(() -> Employment.between("Acme Corp", "Developer", MARCH_2026, JUNE_2025))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The end 2025-06 is before the start 2026-03");
    }

    @Test
    @DisplayName("education checks its institution, qualification and dates")
    void educationValidates() {
        assertThatThrownBy(() -> Education.ongoing("State University", "", JUNE_2025))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The qualification must not be blank");
        assertThatThrownBy(() -> Education.between("State University", "BS CS", MARCH_2026, JUNE_2025))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a certification cannot expire before it was issued")
    void certificationExpiryAfterIssue() {
        assertThatThrownBy(() -> Certification.expiring("CCNA", "Cisco", MARCH_2026, JUNE_2025))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The expiry 2025-06 is before the issue date 2026-03");
        assertThat(Certification.of("CCNA", "Cisco", MARCH_2026).expires()).isEmpty();
    }
}
