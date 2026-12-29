package jobassistant.domain.job;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * What extraction read from one job description (SRS-21). An empty value means the description
 * does not state it (SRS-22). Requirements are listed once each, ignoring case, required ones
 * first; one listed as both required and preferred is required.
 */
public record JobAnalysis(WorkArrangement arrangement, OptionalInt minimumYears, Optional<LocalDate> deadline,
        List<JobRequirement> requirements) {

    public JobAnalysis {
        Objects.requireNonNull(arrangement, "arrangement");
        Objects.requireNonNull(minimumYears, "minimumYears");
        minimumYears.ifPresent(Job::requireYearsInRange);
        Objects.requireNonNull(deadline, "deadline");
        requirements = withoutRepeats(requirements);
    }

    /** An analysis of a description that states nothing. */
    public static JobAnalysis nothingStated() {
        return new JobAnalysis(WorkArrangement.NOT_STATED, OptionalInt.empty(), Optional.empty(), List.of());
    }

    private static List<JobRequirement> withoutRepeats(List<JobRequirement> requirements) {
        List<JobRequirement> kept = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (boolean required : new boolean[] {true, false}) {
            for (JobRequirement requirement : requirements) {
                if (requirement.required() == required
                        && seen.add(requirement.category() + ":" + requirement.text().toLowerCase(Locale.ROOT))) {
                    kept.add(requirement);
                }
            }
        }
        return List.copyOf(kept);
    }
}
