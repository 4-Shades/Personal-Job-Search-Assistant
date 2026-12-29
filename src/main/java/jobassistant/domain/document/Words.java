package jobassistant.domain.document;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reading claims and evidence as words. */
final class Words {

    /** A word where it stands in the text. */
    record Word(String text, int start) {

        String lower() {
            return text.toLowerCase(Locale.ROOT);
        }
    }

    private static final Pattern HIDDEN = Pattern.compile("[\\p{Cf}\\u00AD]");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}](?:[\\p{L}\\p{N}+#.'&]*[\\p{L}\\p{N}+#])?");
    /** Endings that leave a word's meaning. "Java" and "JavaScript" or "JavaFX" stay different. */
    private static final Set<String> ENDINGS = Set.of("", "s", "es", "e", "ed", "d", "ing", "er", "ers", "or", "ors",
            "ment", "ement", "ments", "ion", "ions", "ation", "ations", "y", "ies", "ied", "al", "ally", "ly",
            "ming", "med", "mer", "mers", "ning", "ned", "ting", "ted", "ter", "sis", "ze", "zed", "zing", "se", "sed",
            "sing");
    private static final int SHORTEST_STEM = 3;

    private Words() {
    }

    /** One form for characters that look alike, without hidden ones. */
    static String normalize(String text) {
        return HIDDEN.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).replaceAll("")
                .replaceAll("[\\u2018\\u2019\\u02BC]", "'")
                .replaceAll("[\\u2010-\\u2015\\u2212]", "-")
                .replaceAll("[^\\S\\n]+", " ");
    }

    static List<Word> in(String text) {
        List<Word> words = new ArrayList<>();
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            String word = matcher.group();
            words.add(new Word(word.endsWith("'s") ? word.substring(0, word.length() - 2) : word, matcher.start()));
        }
        return words;
    }

    /** Whether two lower-case words are forms of one word, such as tracking and tracks. */
    static boolean same(String one, String other) {
        if (one.equals(other)) {
            return true;
        }
        int shared = 0;
        while (shared < Math.min(one.length(), other.length()) && one.charAt(shared) == other.charAt(shared)) {
            shared++;
        }
        for (int stem = shared; stem >= Math.max(SHORTEST_STEM, shared - 2); stem--) {
            if (ENDINGS.contains(one.substring(stem)) && ENDINGS.contains(other.substring(stem))) {
                return true;
            }
        }
        return false;
    }

    static boolean anySame(String word, List<Word> words) {
        return words.stream().anyMatch(other -> same(word, other.lower()));
    }
}
