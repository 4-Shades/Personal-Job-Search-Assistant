package jobassistant.domain.profile;

import java.time.YearMonth;
import java.util.Optional;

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

    public boolean isOngoing() {
        return end.isEmpty();
    }

    @Override
    public String kind() {
        return "employment";
    }
}
