package jobassistant.app.matching;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.match.ScoreRounding;

/**
 * Which jobs the list shows (SRS-33). A job that does not state what a filter asks about is left out.
 *
 * @param minimumScore   compared with the score as shown, to one decimal
 * @param location       part of the location, ignoring case; empty for any
 * @param deadlineBefore the deadline must be earlier than this day
 */
public record JobFilter(OptionalDouble minimumScore, String location, Optional<LocalDate> deadlineBefore) {

    public JobFilter {
        Objects.requireNonNull(minimumScore, "minimumScore");
        location = location.strip().toLowerCase(Locale.ROOT);
        Objects.requireNonNull(deadlineBefore, "deadlineBefore");
    }

    public static JobFilter none() {
        return new JobFilter(OptionalDouble.empty(), "", Optional.empty());
    }

    /** @param score the job's score, or empty when it has none */
    public boolean accepts(Job job, OptionalDouble score) {
        return acceptsScore(score) && acceptsLocation(job)
                && deadlineBefore.map(day -> job.deadline().filter(day::isAfter).isPresent()).orElse(true);
    }

    private boolean acceptsScore(OptionalDouble score) {
        return minimumScore.isEmpty() || score.isPresent()
                && new BigDecimal(ScoreRounding.oneDecimal(score.getAsDouble())).doubleValue()
                        >= minimumScore.getAsDouble();
    }

    private boolean acceptsLocation(Job job) {
        return location.isEmpty()
                || job.location().filter(place -> place.toLowerCase(Locale.ROOT).contains(location)).isPresent()
                || location.equals("remote") && job.arrangement() == WorkArrangement.REMOTE;
    }
}
