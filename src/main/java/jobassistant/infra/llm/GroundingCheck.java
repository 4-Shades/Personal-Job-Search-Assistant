package jobassistant.infra.llm;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Checks that an extracted item comes from the job description (R1 in the phase 2
 * spike results).
 *
 * <p>A small model sometimes invents requirements, such as a degree the job never
 * asks for, or copies examples from its own instructions. An invented required
 * qualification would be shown to the user as missing (SRS-32). This check is
 * deterministic, so it does not depend on the model behaving.
 *
 * <p>An item is grounded when at least half of its content words (words other
 * than filler such as "experience" or "with") appear in the description.
 */
final class GroundingCheck {

    /** Words that carry no requirement on their own, stemmed like everything else. */
    private static final Set<String> FILLER = Stream.of(
                    "a", "an", "the", "and", "or", "of", "in", "on", "at", "to", "for", "with", "as", "by", "via",
                    "using", "use", "experience", "knowledge", "skill", "strong", "good", "basic", "solid",
                    "ability", "able", "understanding", "familiar", "familiarity", "proficient", "proficiency",
                    "working", "work", "hands", "related", "field", "relevant", "similar", "etc")
            .map(Terms::stem)
            .collect(Collectors.toUnmodifiableSet());

    private GroundingCheck() {
    }

    static boolean isGrounded(String item, String description) {
        return isGrounded(item, Terms.stemSet(description));
    }

    static boolean isGrounded(String item, Set<String> descriptionStems) {
        List<String> content = Terms.stems(item).stream()
                .filter(stem -> !FILLER.contains(stem))
                .toList();
        if (content.isEmpty()) {
            return false;
        }
        long found = content.stream().filter(stem -> appears(stem, descriptionStems)).count();
        return found * 2 >= content.size();
    }

    /**
     * A word appears when the description has the same stem, or a stem of at least
     * {@value #MIN_PREFIX} letters that the word starts with: "configure" grounds
     * "configuration". Short stems must match exactly, so "java" does not ground
     * "javascript".
     */
    private static boolean appears(String stem, Set<String> descriptionStems) {
        if (descriptionStems.contains(stem)) {
            return true;
        }
        for (String candidate : descriptionStems) {
            if (candidate.length() >= MIN_PREFIX && stem.startsWith(candidate)) {
                return true;
            }
        }
        return false;
    }

    private static final int MIN_PREFIX = 5;
}
