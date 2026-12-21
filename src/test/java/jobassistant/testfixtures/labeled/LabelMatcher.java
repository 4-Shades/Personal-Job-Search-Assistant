package jobassistant.testfixtures.labeled;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Decides whether an extracted item matches a label.
 *
 * <p>Both sides are normalized: lowercase, punctuation other than {@code + # .}
 * replaced by spaces, trailing dots dropped, and a plural {@code s} removed from
 * words longer than three letters. An item matches a label when its normalized
 * form contains one of the label's {@code |}-separated spellings as whole words.
 * So "Experience with Spring Boot" matches "Spring Boot", but "Java" does not
 * match "JavaScript".
 */
public final class LabelMatcher {

    private LabelMatcher() {
    }

    public static boolean matchesAny(String label, Collection<String> items) {
        return items.stream().anyMatch(item -> matches(label, item));
    }

    public static boolean matches(String label, String item) {
        String haystack = " " + normalize(item) + " ";
        for (String spelling : spellings(label)) {
            String needle = normalize(spelling);
            if (!needle.isEmpty() && haystack.contains(" " + needle + " ")) {
                return true;
            }
        }
        return false;
    }

    /** The first spelling of a label, for reports. */
    public static String display(String label) {
        return spellings(label).getFirst();
    }

    static List<String> spellings(String label) {
        return Arrays.stream(label.split("\\|")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    static String normalize(String text) {
        var cleaned = new StringBuilder(text.length());
        for (char c : text.toLowerCase(Locale.ROOT).toCharArray()) {
            cleaned.append(Character.isLetterOrDigit(c) || c == '+' || c == '#' || c == '.' ? c : ' ');
        }
        return Arrays.stream(cleaned.toString().split("\\s+"))
                .map(LabelMatcher::trimTrailingDots)
                .filter(token -> !token.isEmpty())
                .map(LabelMatcher::singular)
                .collect(Collectors.joining(" "));
    }

    private static String trimTrailingDots(String token) {
        int end = token.length();
        while (end > 0 && token.charAt(end - 1) == '.') {
            end--;
        }
        return token.substring(0, end);
    }

    private static String singular(String token) {
        boolean plural = token.length() > 3 && token.endsWith("s") && !token.endsWith("ss");
        return plural ? token.substring(0, token.length() - 1) : token;
    }
}
