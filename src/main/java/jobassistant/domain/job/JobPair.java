package jobassistant.domain.job;

import java.util.Objects;

/** Two different jobs, in no particular order: {@code of(a, b)} equals {@code of(b, a)}. */
public record JobPair(JobId first, JobId second) {

    public JobPair {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(second, "second");
        if (first.value().compareTo(second.value()) >= 0) {
            throw new IllegalArgumentException("Use JobPair.of for two different jobs");
        }
    }

    public static JobPair of(JobId one, JobId other) {
        Objects.requireNonNull(one, "one");
        Objects.requireNonNull(other, "other");
        if (one.equals(other)) {
            throw new IllegalArgumentException("A job cannot pair with itself");
        }
        return one.value().compareTo(other.value()) < 0 ? new JobPair(one, other) : new JobPair(other, one);
    }
}
