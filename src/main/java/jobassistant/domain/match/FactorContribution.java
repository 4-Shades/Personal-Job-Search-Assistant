package jobassistant.domain.match;

import java.util.Objects;
import java.util.OptionalDouble;

/**
 * One line of the score explanation (SRS-69).
 *
 * @param factor           the factor
 * @param value            the factor value, empty when the job does not state the factor
 * @param configuredWeight the weight from the settings
 * @param weightUsed       the weight after rescaling over the stated factors, 0 when excluded
 * @param points           the contribution to M, from 0 to 100; the points of all factors total M
 */
public record FactorContribution(
        Factor factor, OptionalDouble value, double configuredWeight, double weightUsed, double points) {

    public FactorContribution {
        Objects.requireNonNull(factor, "factor");
        Objects.requireNonNull(value, "value");
    }

    /** True when the job does not state the factor (SRS-28). */
    public boolean isExcluded() {
        return value.isEmpty();
    }
}
