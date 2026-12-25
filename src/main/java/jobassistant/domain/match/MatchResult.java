package jobassistant.domain.match;

import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * A job's match score M and its explanation.
 *
 * @param score         M from 0 to 100, unrounded (A1); empty when no stated factor has weight
 * @param contributions one per factor, in factor order
 */
public record MatchResult(OptionalDouble score, List<FactorContribution> contributions) {

    public static final String NOT_SCORABLE = "Not scorable";

    public MatchResult {
        Objects.requireNonNull(score, "score");
        contributions = List.copyOf(contributions);
        if (contributions.size() != Factor.values().length) {
            throw new IllegalArgumentException("One contribution per factor is required");
        }
    }

    public boolean isScorable() {
        return score.isPresent();
    }

    /** The factors the job does not state, in factor order (SRS-28). */
    public List<Factor> excluded() {
        return contributions.stream()
                .filter(FactorContribution::isExcluded)
                .map(FactorContribution::factor)
                .toList();
    }

    public FactorContribution contribution(Factor factor) {
        return contributions.get(factor.ordinal());
    }

    public double weightUsed(Factor factor) {
        return contribution(factor).weightUsed();
    }

    /** M to one decimal, half up (A1), or {@value #NOT_SCORABLE}. */
    public String displayScore() {
        return score.isPresent() ? ScoreRounding.oneDecimal(score.getAsDouble()) : NOT_SCORABLE;
    }
}
