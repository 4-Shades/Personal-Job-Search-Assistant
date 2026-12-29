package jobassistant.domain.profile;

import java.time.YearMonth;
import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/** An employer, job title and dates (SRS-12). No end means the job is ongoing. */
public record Employment(String employer, String title, YearMonth start, Optional<YearMonth> end)
        implements StructuredField {

    public Employment {
        employer = FieldChecks.required(employer, "employer");
        title = FieldChecks.required(title, "title");
        FieldChecks.notBefore(end, start, "end", "start");
    }

    public static Employment between(String employer, String title, YearMonth start, YearMonth end) {
        return new Employment(employer, title, start, Optional.of(end));
    }

    public static Employment ongoing(String employer, String title, YearMonth start) {
        return new Employment(employer, title, start, Optional.empty());
    }

    /** The months with at least one of these jobs, up to the current one. Overlapping jobs count once. */
    public static int months(Collection<Employment> employments, YearMonth today) {
        Set<YearMonth> worked = new HashSet<>();
        for (Employment employment : employments) {
            YearMonth end = employment.end().map(last -> last.plusMonths(1)).filter(after -> after.isBefore(today))
                    .orElse(today);
            for (YearMonth month = employment.start(); month.isBefore(end); month = month.plusMonths(1)) {
                worked.add(month);
            }
        }
        return worked.size();
    }

    public boolean isOngoing() {
        return end.isEmpty();
    }

    @Override
    public String kind() {
        return "employment";
    }
}
