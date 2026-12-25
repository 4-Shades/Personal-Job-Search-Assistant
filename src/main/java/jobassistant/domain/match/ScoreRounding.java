package jobassistant.domain.match;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Rounding for display only; scores are kept unrounded (assumption A1). */
public final class ScoreRounding {

    /** Digits kept before rounding, which removes floating-point noise such as 0.30000000000000004. */
    private static final int NOISE_SCALE = 9;

    private ScoreRounding() {
    }

    /** One decimal place, half up: 69.375 is shown as 69.4. */
    public static String oneDecimal(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new IllegalArgumentException("Not a finite number: " + value);
        }
        return BigDecimal.valueOf(value)
                .setScale(NOISE_SCALE, RoundingMode.HALF_UP)
                .setScale(1, RoundingMode.HALF_UP)
                .toPlainString();
    }
}
