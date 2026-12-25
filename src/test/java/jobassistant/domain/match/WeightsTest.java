package jobassistant.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** TDD.md test list 6.2. */
@Tag("unit")
@Tag("SRS-29")
@DisplayName("Weights")
class WeightsTest {

    @Test
    @DisplayName("defaults are S 0.30, T 0.25, E 0.20, P 0.15, C 0.10")
    void defaults() {
        Weights weights = Weights.defaults();

        assertThat(weights.get(Factor.SKILLS)).isEqualTo(0.30);
        assertThat(weights.get(Factor.TECHNOLOGY)).isEqualTo(0.25);
        assertThat(weights.get(Factor.EXPERIENCE)).isEqualTo(0.20);
        assertThat(weights.get(Factor.PROJECTS)).isEqualTo(0.15);
        assertThat(weights.get(Factor.CAREER)).isEqualTo(0.10);
    }

    @ParameterizedTest(name = "accepts {0}, {1}, {2}, {3}, {4}")
    @DisplayName("accepts weights that total 1.00 within 0.001 (A2)")
    @CsvSource({
        "0.30, 0.25, 0.20, 0.15, 0.10",
        "0.20, 0.20, 0.20, 0.20, 0.20",
        "1.00, 0.00, 0.00, 0.00, 0.00",
        "0.301, 0.25, 0.20, 0.15, 0.10",
        "0.299, 0.25, 0.20, 0.15, 0.10",
    })
    void acceptsTotalWithinTolerance(double s, double t, double e, double p, double c) {
        Weights weights = Weights.of(s, t, e, p, c);

        assertThat(weights.total()).isCloseTo(1.0, within(0.0011));
    }

    @Test
    @DisplayName("rejects weights totaling 1.10 and reports the actual total")
    void rejectsTotalOtherThanOne() {
        assertThatThrownBy(() -> Weights.of(0.40, 0.25, 0.20, 0.15, 0.10))
                .isInstanceOfSatisfying(InvalidWeightsException.class,
                        e -> assertThat(e.total()).isCloseTo(1.10, within(1e-9)))
                .hasMessage("The weights total 1.10 and must total 1.00");
    }

    @ParameterizedTest(name = "rejects {0}, {1}, {2}, {3}, {4}")
    @DisplayName("rejects weights just outside the tolerance")
    @CsvSource({
        "0.302, 0.25, 0.20, 0.15, 0.10",
        "0.298, 0.25, 0.20, 0.15, 0.10",
    })
    void rejectsTotalJustOutsideTolerance(double s, double t, double e, double p, double c) {
        assertThatThrownBy(() -> Weights.of(s, t, e, p, c))
                .isInstanceOf(InvalidWeightsException.class);
    }

    @Test
    @DisplayName("rejects a negative weight even when the total is 1.00")
    void rejectsNegativeWeight() {
        assertThatThrownBy(() -> Weights.of(0.40, -0.10, 0.40, 0.20, 0.10))
                .isInstanceOf(InvalidWeightsException.class)
                .hasMessage("The weight for Technology (T) must not be negative");
    }

    @Test
    @DisplayName("rejects a weight that is not a number")
    void rejectsNaN() {
        assertThatThrownBy(() -> Weights.of(Double.NaN, 0.25, 0.20, 0.15, 0.10))
                .isInstanceOf(InvalidWeightsException.class)
                .hasMessage("The weight for Skills (S) must be a number");
    }

    @Test
    @DisplayName("is a value: equal weights are equal, and its map view cannot change it")
    void isImmutableValue() {
        Weights weights = Weights.of(0.20, 0.20, 0.20, 0.20, 0.20);
        Map<Factor, Double> view = weights.asMap();

        assertThat(weights).isEqualTo(Weights.of(0.20, 0.20, 0.20, 0.20, 0.20));
        assertThatThrownBy(() -> view.put(Factor.SKILLS, 0.9))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(weights.get(Factor.SKILLS)).isEqualTo(0.20);
    }
}
