package jobassistant.infra.llm;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Splits text into comparable word stems, shared by the grounding check and the
 * technology dictionary.
 *
 * <p>Tokens keep {@code + # .} so that C++, C# and Node.js survive. A light
 * stemmer removes common English endings so that "wireframing" and "wireframes"
 * compare equal. It is deliberately crude: both sides of every comparison go
 * through the same steps, so consistency matters more than linguistic accuracy.
 */
final class Terms {

    private Terms() {
    }

    /** Lowercase tokens, without stemming. */
    static List<String> tokens(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace('’', '\'');
        var cleaned = new StringBuilder(lower.length());
        for (char c : lower.toCharArray()) {
            cleaned.append(Character.isLetterOrDigit(c) || c == '+' || c == '#' || c == '.' || c == '\'' ? c : ' ');
        }
        List<String> tokens = new ArrayList<>();
        for (String raw : cleaned.toString().split("\\s+")) {
            String token = trimTrailingDots(raw.replace("'s", "").replace("'", ""));
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    /** Stemmed tokens in order, duplicates kept. */
    static List<String> stems(String text) {
        return tokens(text).stream().map(Terms::stem).toList();
    }

    /** The set of stems in a text. */
    static Set<String> stemSet(String text) {
        return new LinkedHashSet<>(stems(text));
    }

    static String stem(String token) {
        String s = token;
        if (s.endsWith("ing") && s.length() > 5) {
            s = s.substring(0, s.length() - 3);
        } else if (s.endsWith("es") && s.length() > 4) {
            s = s.substring(0, s.length() - 2);
        } else if (s.endsWith("ed") && s.length() > 4) {
            s = s.substring(0, s.length() - 2);
        } else if (s.endsWith("s") && !s.endsWith("ss") && s.length() > 3) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.endsWith("e") && s.length() > 4) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static String trimTrailingDots(String token) {
        int end = token.length();
        while (end > 0 && token.charAt(end - 1) == '.') {
            end--;
        }
        return token.substring(0, end);
    }
}
