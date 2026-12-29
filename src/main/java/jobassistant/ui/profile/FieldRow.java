package jobassistant.ui.profile;

import java.time.YearMonth;
import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;

/** One structured field of the profile as the list shows it. */
public record FieldRow(StructuredField field, String text) {

    public FieldRow {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(text, "text");
    }

    public static FieldRow of(StructuredField field) {
        return new FieldRow(field, switch (field) {
            case Employment e -> "Employment: " + e.title() + " at " + e.employer() + ", " + span(e.start(), e.end());
            case Education e -> "Education: " + e.qualification() + ", " + e.institution() + ", "
                    + span(e.start(), e.end());
            case Certification c -> "Certification: " + c.name() + " from " + c.issuer() + ", issued " + c.issued()
                    + c.expires().map(expires -> ", expires " + expires).orElse("");
        });
    }

    private static String span(YearMonth start, Optional<YearMonth> end) {
        return start + " to " + end.map(YearMonth::toString).orElse("now");
    }

    @Override
    public String toString() {
        return text;
    }
}
