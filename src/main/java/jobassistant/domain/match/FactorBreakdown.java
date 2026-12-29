package jobassistant.domain.match;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** The factor values of one job, with the reasons behind each in words (SRS-28, SRS-30, SRS-69). */
public record FactorBreakdown(FactorValues values, Map<Factor, List<String>> reasons) {

    public FactorBreakdown {
        Objects.requireNonNull(values, "values");
        Map<Factor, List<String>> copy = new EnumMap<>(Factor.class);
        for (Factor factor : Factor.values()) {
            copy.put(factor, List.copyOf(reasons.getOrDefault(factor, List.of())));
        }
        reasons = java.util.Collections.unmodifiableMap(copy);
    }

    /** For an excluded factor, the one reason why it is excluded. */
    public List<String> reasons(Factor factor) {
        return reasons.get(factor);
    }
}
