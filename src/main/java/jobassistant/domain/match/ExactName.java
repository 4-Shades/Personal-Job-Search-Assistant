package jobassistant.domain.match;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Whether a text names something exactly: "Java" is named in "Java programming" but not in
 * "JavaScript". Case does not matter, except for names of one or two letters, such as Go, R and C,
 * which are also ordinary words or parts of others.
 */
public final class ExactName {

    private static final int SHORT = 2;
    private static final Pattern SEPARATE_VERSION = Pattern.compile("^(.+?)\\s+v?\\d[\\dx.]*\\+?$");
    /** HTML5 is HTML, but S3 and EC2 are names of their own. */
    private static final Pattern ATTACHED_VERSION = Pattern.compile("^(\\p{L}{3,})\\d[\\d.]*$");

    private ExactName() {
    }

    public static boolean in(String name, String text) {
        String wanted = name.strip();
        boolean isShort = wanted.length() <= SHORT;
        String words = Arrays.stream(wanted.split("[\\s-]+")).filter(word -> !word.isEmpty()).map(Pattern::quote)
                .collect(Collectors.joining("[\\s-]+"));
        if (words.isEmpty()) {
            return false;
        }
        // A version may follow directly (HTML5), except after a short name.
        String before = isShort ? "(?<![\\p{L}\\p{N}+#.&-])" : "(?<![\\p{L}\\p{N}+#.])";
        String after = isShort ? "(?![\\p{L}\\p{N}+#&-]|\\.\\p{L})" : "(?![\\p{L}+#]|\\.\\p{L})";
        int flags = isShort ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        return Pattern.compile(before + words + after, flags).matcher(text).find();
    }

    /** "Java" for "Java 17"; the name itself when it has no version. */
    static String withoutVersion(String name) {
        for (Pattern pattern : new Pattern[] {SEPARATE_VERSION, ATTACHED_VERSION}) {
            Matcher matcher = pattern.matcher(name.strip());
            if (matcher.matches()) {
                return matcher.group(1);
            }
        }
        return name.strip();
    }
}
