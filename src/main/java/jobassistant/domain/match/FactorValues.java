package jobassistant.domain.match;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;

/**
 * A value from 0 to 1 for each factor the job states. A factor the job does not state
 * has no value and is excluded from the score (SRS-28).
 */
public final class FactorValues {

    private final Map<Factor, Double> stated;

    private FactorValues(Map<Factor, Double> stated) {
        this.stated = new EnumMap<>(stated);
    }

    /** Every factor stated. */
    public static FactorValues of(double skills, double technology, double experience, double projects, double career) {
        return builder().skills(skills).technology(technology).experience(experience)
                .projects(projects).career(career).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public boolean isStated(Factor factor) {
        return stated.containsKey(factor);
    }

    /** Empty when the job does not state the factor. */
    public OptionalDouble value(Factor factor) {
        Double value = stated.get(factor);
        return value == null ? OptionalDouble.empty() : OptionalDouble.of(value);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FactorValues that && stated.equals(that.stated);
    }

    @Override
    public int hashCode() {
        return stated.hashCode();
    }

    @Override
    public String toString() {
        return "FactorValues" + stated;
    }

    /** Every factor must be given a value or marked not stated before {@link #build()}. */
    public static final class Builder {

        private final Map<Factor, Double> values = new EnumMap<>(Factor.class);
        private final Set<Factor> notStated = EnumSet.noneOf(Factor.class);

        private Builder() {
        }

        public Builder value(Factor factor, double value) {
            Objects.requireNonNull(factor, "factor");
            if (!(value >= 0.0 && value <= 1.0)) {
                throw new IllegalArgumentException(
                        "The value for " + factor.displayName() + " must be between 0 and 1, was " + value);
            }
            notStated.remove(factor);
            values.put(factor, value);
            return this;
        }

        public Builder notStated(Factor factor) {
            Objects.requireNonNull(factor, "factor");
            values.remove(factor);
            notStated.add(factor);
            return this;
        }

        public Builder skills(double value) {
            return value(Factor.SKILLS, value);
        }

        public Builder technology(double value) {
            return value(Factor.TECHNOLOGY, value);
        }

        public Builder experience(double value) {
            return value(Factor.EXPERIENCE, value);
        }

        public Builder projects(double value) {
            return value(Factor.PROJECTS, value);
        }

        public Builder career(double value) {
            return value(Factor.CAREER, value);
        }

        public Builder skillsNotStated() {
            return notStated(Factor.SKILLS);
        }

        public Builder technologyNotStated() {
            return notStated(Factor.TECHNOLOGY);
        }

        public Builder experienceNotStated() {
            return notStated(Factor.EXPERIENCE);
        }

        public Builder projectsNotStated() {
            return notStated(Factor.PROJECTS);
        }

        public Builder careerNotStated() {
            return notStated(Factor.CAREER);
        }

        public FactorValues build() {
            for (Factor factor : Factor.values()) {
                if (!values.containsKey(factor) && !notStated.contains(factor)) {
                    throw new IllegalStateException(
                            "No value and no \"not stated\" given for " + factor.displayName());
                }
            }
            return new FactorValues(values);
        }
    }
}
