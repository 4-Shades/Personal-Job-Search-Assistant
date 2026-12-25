package jobassistant.domain.match;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Computes M = 100 × Σ wᵢ·fᵢ over the factors the job states, with the weights of the stated
 * factors rescaled to total 1 (SRS-26, SRS-28).
 *
 * <p>The arithmetic is decimal, so weights and values entered as decimals give the result a
 * person gets by hand: 69.375, not 69.37499999999999 (V7).
 */
public final class MatchScorer {

    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final Weights weights;

    public MatchScorer(Weights weights) {
        this.weights = Objects.requireNonNull(weights, "weights");
    }

    public Weights weights() {
        return weights;
    }

    public MatchResult score(FactorValues values) {
        Objects.requireNonNull(values, "values");

        BigDecimal statedTotal = BigDecimal.ZERO;
        for (Factor factor : Factor.values()) {
            if (values.isStated(factor)) {
                statedTotal = statedTotal.add(decimal(weights.get(factor)));
            }
        }
        boolean scorable = statedTotal.signum() > 0;

        List<FactorContribution> contributions = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Factor factor : Factor.values()) {
            OptionalDouble value = values.value(factor);
            BigDecimal weightUsed = BigDecimal.ZERO;
            BigDecimal points = BigDecimal.ZERO;
            if (value.isPresent() && scorable) {
                BigDecimal weight = decimal(weights.get(factor));
                weightUsed = weight.divide(statedTotal, PRECISION);
                points = HUNDRED.multiply(weight).multiply(decimal(value.getAsDouble()))
                        .divide(statedTotal, PRECISION);
                total = total.add(points);
            }
            contributions.add(new FactorContribution(
                    factor, value, weights.get(factor), weightUsed.doubleValue(), points.doubleValue()));
        }

        OptionalDouble score = scorable
                ? OptionalDouble.of(clamp(total.doubleValue()))
                : OptionalDouble.empty();
        return new MatchResult(score, contributions);
    }

    /** The shortest decimal that names the double, so 0.3 is 0.3 and not 0.299999.... */
    private static BigDecimal decimal(double value) {
        return BigDecimal.valueOf(value);
    }

    private static double clamp(double score) {
        return Math.max(0.0, Math.min(100.0, score));
    }
}
