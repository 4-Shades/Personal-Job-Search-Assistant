package jobassistant.testfixtures.labeled;

import java.util.List;

/**
 * The expected extraction for one labeled job description. See
 * {@code src/test/resources/jobs/labeled/README.md} for the format. Each label may
 * list accepted spellings separated by {@code |}.
 */
public record JobLabels(
        List<String> requiredSkills,
        List<String> requiredTechnologies,
        List<String> preferredSkills,
        List<String> preferredTechnologies,
        List<String> requiredQualifications,
        List<String> preferredQualifications,
        Integer minimumYearsExperience,
        String workArrangement,
        String deadline) {

    public JobLabels {
        requiredSkills = orEmpty(requiredSkills);
        requiredTechnologies = orEmpty(requiredTechnologies);
        preferredSkills = orEmpty(preferredSkills);
        preferredTechnologies = orEmpty(preferredTechnologies);
        requiredQualifications = orEmpty(requiredQualifications);
        preferredQualifications = orEmpty(preferredQualifications);
    }

    /** Every label in every list, used to tell real misses from extra items. */
    public List<String> all() {
        return java.util.stream.Stream.of(requiredSkills, requiredTechnologies, preferredSkills,
                        preferredTechnologies, requiredQualifications, preferredQualifications)
                .flatMap(List::stream)
                .toList();
    }

    private static List<String> orEmpty(List<String> list) {
        return list == null ? List.of() : List.copyOf(list);
    }
}
