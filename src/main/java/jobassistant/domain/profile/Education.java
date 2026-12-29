package jobassistant.domain.profile;

import java.time.YearMonth;
import java.util.Optional;

/** A degree, course or program and its dates (SRS-12). No end means it is in progress. */
public record Education(String institution, String qualification, YearMonth start, Optional<YearMonth> end)
        implements StructuredField {

    public Education {
        institution = FieldChecks.required(institution, "institution");
        qualification = FieldChecks.required(qualification, "qualification");
        FieldChecks.notBefore(end, start, "end", "start");
    }

    public static Education between(String institution, String qualification, YearMonth start, YearMonth end) {
        return new Education(institution, qualification, start, Optional.of(end));
    }

    public static Education ongoing(String institution, String qualification, YearMonth start) {
        return new Education(institution, qualification, start, Optional.empty());
    }

    /** Whether it ended by that month. */
    public boolean isCompletedBy(YearMonth today) {
        return end.filter(last -> !last.isAfter(today)).isPresent();
    }

    @Override
    public String kind() {
        return "education entry";
    }
}
