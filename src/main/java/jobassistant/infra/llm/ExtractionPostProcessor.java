package jobassistant.infra.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import jobassistant.domain.job.WorkArrangement;

/**
 * Deterministic clean-up applied to every extraction (R1, R3 and R4 in the phase 2
 * spike results):
 *
 * <ol>
 *   <li>drops items that are not grounded in the description, and reports them;</li>
 *   <li>moves known technologies from the skills lists to the technologies lists;</li>
 *   <li>takes the deadline and minimum years from the text when it states them;</li>
 *   <li>records the work arrangement as not stated when the text has no wording for it.</li>
 * </ol>
 */
public final class ExtractionPostProcessor {

    /** The cleaned requirements and what was changed, for review and reports. */
    public record Result(ExtractedJobRequirements requirements, List<String> dropped, List<String> moved) {

        public Result {
            dropped = List.copyOf(dropped);
            moved = List.copyOf(moved);
        }
    }

    private final TechnologyDictionary dictionary;

    public ExtractionPostProcessor(TechnologyDictionary dictionary) {
        this.dictionary = Objects.requireNonNull(dictionary, "dictionary");
    }

    public Result process(String description, ExtractedJobRequirements raw) {
        Set<String> descriptionStems = Terms.stemSet(description);
        List<String> dropped = new ArrayList<>();
        List<String> moved = new ArrayList<>();

        List<String> requiredSkills = grounded("requiredSkills", raw.requiredSkills(), descriptionStems, dropped);
        List<String> requiredTechnologies =
                grounded("requiredTechnologies", raw.requiredTechnologies(), descriptionStems, dropped);
        List<String> preferredSkills = grounded("preferredSkills", raw.preferredSkills(), descriptionStems, dropped);
        List<String> preferredTechnologies =
                grounded("preferredTechnologies", raw.preferredTechnologies(), descriptionStems, dropped);
        List<String> requiredQualifications =
                grounded("requiredQualifications", raw.requiredQualifications(), descriptionStems, dropped);
        List<String> preferredQualifications =
                grounded("preferredQualifications", raw.preferredQualifications(), descriptionStems, dropped);

        List<String> newRequiredTechnologies = new ArrayList<>(requiredTechnologies);
        requiredSkills = moveTechnologies(requiredSkills, newRequiredTechnologies, moved);
        List<String> newPreferredTechnologies = new ArrayList<>(preferredTechnologies);
        preferredSkills = moveTechnologies(preferredSkills, newPreferredTechnologies, moved);

        String deadline = TextFields.deadline(description).map(Object::toString).orElse(raw.deadline());
        Integer years = TextFields.minimumYears(description).stream().boxed().findFirst()
                .orElse(raw.minimumYearsExperience());
        WorkArrangement arrangement = TextFields.mentions(raw.workArrangement(), description)
                ? raw.workArrangement()
                : WorkArrangement.NOT_STATED;

        var cleaned = new ExtractedJobRequirements(
                requiredSkills, List.copyOf(newRequiredTechnologies),
                preferredSkills, List.copyOf(newPreferredTechnologies),
                requiredQualifications, preferredQualifications,
                years, arrangement, deadline);
        return new Result(cleaned, dropped, moved);
    }

    private static List<String> grounded(String listName, List<String> items, Set<String> descriptionStems,
            List<String> dropped) {
        List<String> kept = new ArrayList<>();
        for (String item : items) {
            if (GroundingCheck.isGrounded(item, descriptionStems)) {
                kept.add(item);
            } else {
                dropped.add(listName + ": " + item);
            }
        }
        return List.copyOf(kept);
    }

    private List<String> moveTechnologies(List<String> skills, List<String> technologies, List<String> moved) {
        List<String> remaining = new ArrayList<>();
        for (String item : skills) {
            if (!dictionary.isTechnology(item)) {
                remaining.add(item);
            } else if (!containsIgnoringCase(technologies, item)) {
                technologies.add(item);
                moved.add(item);
            }
        }
        return List.copyOf(remaining);
    }

    private static boolean containsIgnoringCase(List<String> items, String item) {
        String key = item.toLowerCase(Locale.ROOT);
        return items.stream().anyMatch(existing -> existing.toLowerCase(Locale.ROOT).equals(key));
    }
}
