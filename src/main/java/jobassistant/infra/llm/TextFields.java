package jobassistant.infra.llm;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import jobassistant.domain.job.WorkArrangement;

/**
 * Reads the application deadline and the minimum years of experience straight
 * from the text with regular expressions (R3 in the phase 2 spike results).
 *
 * <p>When these find a value it is used instead of the model's, because a pattern
 * match is predictable and the model is not. When they find nothing, the model's
 * value stands (SRS-22).
 */
final class TextFields {

    private static final String MONTH =
            "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?"
                    + "|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)";

    /** A line must contain one of these words for its date to count as a deadline. */
    private static final Pattern DEADLINE_WORD = Pattern.compile(
            "(?i)\\b(apply|applications?|deadline|closes?|closing|closed|until|before|due|submit|send)\\b");

    private static final Pattern MONTH_DAY_YEAR = Pattern.compile(
            "(?i)\\b" + MONTH + "\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})\\b");
    private static final Pattern DAY_MONTH_YEAR = Pattern.compile(
            "(?i)\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+" + MONTH + "\\.?,?\\s+(\\d{4})\\b");
    private static final Pattern ISO = Pattern.compile("\\b(\\d{4})-(\\d{1,2})-(\\d{1,2})\\b");

    private static final Map<String, Integer> NUMBER_WORDS = Map.of(
            "one", 1, "two", 2, "three", 3, "four", 4, "five", 5,
            "six", 6, "seven", 7, "eight", 8, "nine", 9, "ten", 10);

    private static final Pattern YEARS = Pattern.compile(
            "(?i)\\b(\\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten)\\s*(?:\\+|plus)?\\s*"
                    + "(?:or more\\s+)?(?:(?:-|–|to)\\s*\\d{1,2}\\s*)?years?\\b(?!\\s+(?:ago|old))");

    private static final int MAX_YEARS = 40;

    private static final Pattern REMOTE = Pattern.compile(
            "(?i)\\b(remote(?:ly)?|work(?:ing)?[ -]from[ -](?:home|anywhere)|wfh|home[ -]?based|telecommut\\w*)\\b");
    private static final Pattern ONSITE = Pattern.compile(
            "(?i)\\b(on[ -]?site|offices?|in[ -]person|on[ -]premises|on[ -]location)\\b");
    private static final Pattern HYBRID = Pattern.compile("(?i)\\bhybrid\\b");

    private TextFields() {
    }

    /** The first valid date on a line that mentions applying or a deadline. */
    static Optional<LocalDate> deadline(String text) {
        for (String line : text.split("\\R")) {
            if (DEADLINE_WORD.matcher(line).find()) {
                Optional<LocalDate> date = firstDate(line);
                if (date.isPresent()) {
                    return date;
                }
            }
        }
        return Optional.empty();
    }

    /** The smallest number of years of experience stated. */
    static OptionalInt minimumYears(String text) {
        Matcher m = YEARS.matcher(text);
        int min = Integer.MAX_VALUE;
        while (m.find()) {
            String n = m.group(1).toLowerCase(Locale.ROOT);
            int years = NUMBER_WORDS.containsKey(n) ? NUMBER_WORDS.get(n) : Integer.parseInt(n);
            if (years <= MAX_YEARS) {
                min = Math.min(min, years);
            }
        }
        return min == Integer.MAX_VALUE ? OptionalInt.empty() : OptionalInt.of(min);
    }

    /**
     * Whether the text has any wording for the work arrangement the model read (open item O4 in
     * decision 0002). This only rejects: "hybrid cloud" or "remote servers" say nothing about where
     * the work is done, so the words alone never set a value.
     */
    static boolean mentions(WorkArrangement arrangement, String text) {
        return switch (arrangement) {
            case REMOTE -> REMOTE.matcher(text).find();
            case ONSITE -> ONSITE.matcher(text).find();
            case HYBRID -> HYBRID.matcher(text).find()
                    || (REMOTE.matcher(text).find() && ONSITE.matcher(text).find());
            case NOT_STATED -> true;
        };
    }

    private static Optional<LocalDate> firstDate(String line) {
        LocalDate best = null;
        int bestStart = Integer.MAX_VALUE;
        for (Pattern pattern : List.of(MONTH_DAY_YEAR, DAY_MONTH_YEAR, ISO)) {
            Matcher m = pattern.matcher(line);
            while (m.find()) {
                Optional<LocalDate> date = toDate(pattern, m);
                if (date.isPresent() && m.start() < bestStart) {
                    best = date.get();
                    bestStart = m.start();
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static Optional<LocalDate> toDate(Pattern pattern, Matcher m) {
        try {
            if (pattern == ISO) {
                return Optional.of(LocalDate.of(
                        Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))));
            }
            boolean monthFirst = pattern == MONTH_DAY_YEAR;
            String month = monthFirst ? m.group(1) : m.group(2);
            int day = Integer.parseInt(monthFirst ? m.group(2) : m.group(1));
            return Optional.of(LocalDate.of(Integer.parseInt(m.group(3)), monthNumber(month), day));
        } catch (DateTimeException | NumberFormatException notADate) {
            return Optional.empty();
        }
    }

    private static int monthNumber(String name) {
        String prefix = name.toLowerCase(Locale.ROOT).substring(0, 3);
        return switch (prefix) {
            case "jan" -> 1;
            case "feb" -> 2;
            case "mar" -> 3;
            case "apr" -> 4;
            case "may" -> 5;
            case "jun" -> 6;
            case "jul" -> 7;
            case "aug" -> 8;
            case "sep" -> 9;
            case "oct" -> 10;
            case "nov" -> 11;
            case "dec" -> 12;
            default -> throw new DateTimeException("Unknown month " + name);
        };
    }
}
