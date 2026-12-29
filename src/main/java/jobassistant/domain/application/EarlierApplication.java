package jobassistant.domain.application;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import jobassistant.domain.job.Job;

/** An application already sent. The user is warned before approving another for the same position (SRS-51). */
public record EarlierApplication(String company, String position, Instant appliedAt) {

    public EarlierApplication {
        Objects.requireNonNull(company, "company");
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(appliedAt, "appliedAt");
    }

    /**
     * Those for the job's company and position, compared like possible duplicates (assumption A5),
     * whatever the location. A job that does not state both matches none.
     */
    public static List<EarlierApplication> sameAs(Job job, Collection<EarlierApplication> earlier) {
        return earlier.stream()
                .filter(sent -> job.company().map(EarlierApplication::fold).filter(fold(sent.company())::equals)
                        .isPresent())
                .filter(sent -> job.title().map(EarlierApplication::fold).filter(fold(sent.position())::equals)
                        .isPresent())
                .toList();
    }

    private static String fold(String value) {
        return value.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
