package jobassistant.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Factor values are the inputs to the formula (TDD.md test list 6.1). */
@Tag("unit")
@Tag("SRS-26")
@Tag("SRS-28")
@DisplayName("Factor values")
class FactorValuesTest {

    @ParameterizedTest(name = "rejects {0}")
    @DisplayName("rejects a factor value below 0 or above 1")
    @ValueSource(doubles = {-0.01, 1.01, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsValueOutsideZeroToOne(double value) {
        assertThatThrownBy(() -> FactorValues.builder().skills(value))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("The value for Skills (S) must be between 0 and 1");
    }

    @Test
    @DisplayName("accepts the bounds 0 and 1")
    void acceptsBounds() {
        FactorValues values = FactorValues.of(0.0, 1.0, 0.0, 1.0, 0.0);

        assertThat(values.value(Factor.SKILLS)).hasValue(0.0);
        assertThat(values.value(Factor.TECHNOLOGY)).hasValue(1.0);
    }

    @Test
    @DisplayName("a factor marked not stated has no value")
    void notStatedHasNoValue() {
        FactorValues values = FactorValues.builder()
                .skills(0.8).technology(0.5).experienceNotStated()
                .projects(0.6).career(1.0).build();

        assertThat(values.isStated(Factor.EXPERIENCE)).isFalse();
        assertThat(values.value(Factor.EXPERIENCE)).isEmpty();
        assertThat(values.isStated(Factor.SKILLS)).isTrue();
    }

    @Test
    @DisplayName("every factor must be given a value or marked not stated, so none is left out by mistake")
    void refusesForgottenFactor() {
        var builder = FactorValues.builder().skills(0.8).technology(0.5).projects(0.6).career(1.0);

        assertThatThrownBy(builder::build)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No value and no \"not stated\" given for Experience (E)");
    }
}
