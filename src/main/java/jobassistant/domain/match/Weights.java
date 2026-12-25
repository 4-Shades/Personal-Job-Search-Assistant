package jobassistant.domain.match;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * The factor weights (SRS-29). Each is at least 0 and they total 1.00 within
 * {@value #TOLERANCE} (assumption A2). Immutable: new weights are a new value.
 */
public record Weights(double skills, double technology, double experience, double projects, double career) {

    /** Assumption A2. */
    public static final double TOLERANCE = 0.001;

    private static final Weights DEFAULTS = new Weights(0.30, 0.25, 0.20, 0.15, 0.10);

    public Weights {
        for (Factor factor : Factor.values()) {
            double weight = pick(factor, skills, technology, experience, projects, career);
            if (Double.isNaN(weight) || Double.isInfinite(weight)) {
                throw new InvalidWeightsException(
                        "The weight for " + factor.displayName() + " must be a number", Double.NaN);
            }
            if (weight < 0) {
                throw new InvalidWeightsException(
                        "The weight for " + factor.displayName() + " must not be negative",
                        skills + technology + experience + projects + career);
            }
        }
        double total = skills + technology + experience + projects + career;
        if (!withinTolerance(total)) {
            throw new InvalidWeightsException(
                    "The weights total " + formatTotal(total) + " and must total 1.00", total);
        }
    }

    /** S 0.30, T 0.25, E 0.20, P 0.15, C 0.10 (BDD.md section 7). */
    public static Weights defaults() {
        return DEFAULTS;
    }

    public static Weights of(double skills, double technology, double experience, double projects, double career) {
        return new Weights(skills, technology, experience, projects, career);
    }

    public double get(Factor factor) {
        return pick(factor, skills, technology, experience, projects, career);
    }

    public double total() {
        return skills + technology + experience + projects + career;
    }

    /** An unmodifiable view, in factor order. */
    public Map<Factor, Double> asMap() {
        Map<Factor, Double> map = new EnumMap<>(Factor.class);
        for (Factor factor : Factor.values()) {
            map.put(factor, get(factor));
        }
        return Collections.unmodifiableMap(map);
    }

    private static double pick(Factor factor, double s, double t, double e, double p, double c) {
        return switch (factor) {
            case SKILLS -> s;
            case TECHNOLOGY -> t;
            case EXPERIENCE -> e;
            case PROJECTS -> p;
            case CAREER -> c;
        };
    }

    /** Compared after rounding away floating-point noise, so 0.301 + 0.25 + ... counts as 1.001. */
    private static boolean withinTolerance(double total) {
        BigDecimal difference = BigDecimal.valueOf(Math.abs(total - 1.0)).setScale(9, RoundingMode.HALF_UP);
        return difference.compareTo(BigDecimal.valueOf(TOLERANCE)) <= 0;
    }

    /** Two decimals, or up to four when two would hide the problem (1.002, not 1.00). */
    private static String formatTotal(double total) {
        BigDecimal rounded = BigDecimal.valueOf(total).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros();
        return rounded.scale() < 2 ? rounded.setScale(2, RoundingMode.UNNECESSARY).toPlainString()
                : rounded.toPlainString();
    }
}
