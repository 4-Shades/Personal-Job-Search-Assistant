package jobassistant.testfixtures.labeled;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import jobassistant.infra.llm.ExtractedJobRequirements;

/**
 * How well one extraction matches its labels.
 *
 * <ul>
 *   <li><b>Required recall</b> (the SRS-76 metric): a required skill or technology
 *       label counts as found when it appears in either required list. Whether it
 *       landed under skills or technologies is reported separately as strict
 *       recall, because the match score uses the split (factors S and T).</li>
 *   <li><b>Extras</b>: extracted required items that match no label at all. A
 *       rough precision signal.</li>
 * </ul>
 */
public record ExtractionScore(
        int requiredLabels,
        int requiredFound,
        int requiredFoundStrict,
        int requiredFoundOnlyAsPreferred,
        List<String> missedRequired,
        int preferredLabels,
        int preferredFound,
        int qualificationLabels,
        int qualificationsFound,
        List<String> extras,
        boolean yearsCorrect,
        boolean arrangementCorrect,
        boolean deadlineCorrect) {

    /** Scores an extraction against its labels. */
    public static ExtractionScore of(JobLabels labels, ExtractedJobRequirements extracted) {
        List<String> extractedRequired = concat(extracted.requiredSkills(), extracted.requiredTechnologies());
        List<String> extractedPreferred = concat(extracted.preferredSkills(), extracted.preferredTechnologies());

        int found = 0;
        int strict = 0;
        int onlyAsPreferred = 0;
        List<String> missed = new ArrayList<>();
        for (String label : labels.requiredSkills()) {
            boolean inRequired = LabelMatcher.matchesAny(label, extractedRequired);
            found += inRequired ? 1 : 0;
            strict += LabelMatcher.matchesAny(label, extracted.requiredSkills()) ? 1 : 0;
            if (!inRequired) {
                missed.add(LabelMatcher.display(label));
                onlyAsPreferred += LabelMatcher.matchesAny(label, extractedPreferred) ? 1 : 0;
            }
        }
        for (String label : labels.requiredTechnologies()) {
            boolean inRequired = LabelMatcher.matchesAny(label, extractedRequired);
            found += inRequired ? 1 : 0;
            strict += LabelMatcher.matchesAny(label, extracted.requiredTechnologies()) ? 1 : 0;
            if (!inRequired) {
                missed.add(LabelMatcher.display(label));
                onlyAsPreferred += LabelMatcher.matchesAny(label, extractedPreferred) ? 1 : 0;
            }
        }

        List<String> preferredLabels = concat(labels.preferredSkills(), labels.preferredTechnologies());
        int preferredFound = (int) preferredLabels.stream()
                .filter(label -> LabelMatcher.matchesAny(label, extractedPreferred))
                .count();

        int qualificationsFound = (int) labels.requiredQualifications().stream()
                .filter(label -> LabelMatcher.matchesAny(label, extracted.requiredQualifications()))
                .count();

        List<String> allLabels = labels.all();
        List<String> extras = extractedRequired.stream()
                .filter(item -> allLabels.stream().noneMatch(label -> LabelMatcher.matches(label, item)))
                .toList();

        boolean yearsCorrect = labels.minimumYearsExperience() == null
                ? extracted.minimumYears().isEmpty()
                : extracted.minimumYears().isPresent()
                        && extracted.minimumYears().getAsInt() == labels.minimumYearsExperience();
        boolean arrangementCorrect = extracted.workArrangement().name().equals(labels.workArrangement());
        boolean deadlineCorrect = labels.deadline() == null
                ? extracted.deadlineDate().isEmpty()
                : extracted.deadlineDate().map(d -> d.toString().equals(labels.deadline())).orElse(false);

        return new ExtractionScore(
                labels.requiredSkills().size() + labels.requiredTechnologies().size(),
                found, strict, onlyAsPreferred, List.copyOf(missed),
                preferredLabels.size(), preferredFound,
                labels.requiredQualifications().size(), qualificationsFound,
                extras, yearsCorrect, arrangementCorrect, deadlineCorrect);
    }

    /** The score of a job whose extraction never produced valid output: everything missed. */
    public static ExtractionScore failed(JobLabels labels) {
        List<String> missed = concat(labels.requiredSkills(), labels.requiredTechnologies()).stream()
                .map(LabelMatcher::display)
                .toList();
        return new ExtractionScore(
                missed.size(), 0, 0, 0, missed,
                labels.preferredSkills().size() + labels.preferredTechnologies().size(), 0,
                labels.requiredQualifications().size(), 0,
                List.of(), false, false, false);
    }

    private static List<String> concat(List<String> a, List<String> b) {
        return Stream.concat(a.stream(), b.stream()).toList();
    }
}
