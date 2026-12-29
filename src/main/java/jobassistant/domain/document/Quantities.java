package jobassistant.domain.document;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds durations, months, years and other numbers in a text, written as digits or words. */
final class Quantities {

    /**
     * "Over 3 years".
     *
     * @param months the amount in months, or null when vague, such as "several years"
     * @param over   whether more than that is stated
     */
    record Duration(BigDecimal months, boolean over, String text, int start, int end) {
    }

    private static final Map<String, Integer> VALUES = Map.ofEntries(Map.entry("two", 2), Map.entry("three", 3),
            Map.entry("four", 4), Map.entry("five", 5), Map.entry("six", 6), Map.entry("seven", 7),
            Map.entry("eight", 8), Map.entry("nine", 9), Map.entry("ten", 10), Map.entry("eleven", 11),
            Map.entry("twelve", 12), Map.entry("fifteen", 15), Map.entry("twenty", 20), Map.entry("thirty", 30),
            Map.entry("forty", 40), Map.entry("fifty", 50), Map.entry("dozen", 12), Map.entry("hundred", 100),
            Map.entry("thousand", 1_000), Map.entry("million", 1_000_000));
    private static final String AMOUNT = "\\d{1,4}(?:\\.\\d{1,2})?|one|" + String.join("|", VALUES.keySet());
    private static final Pattern DURATION = Pattern.compile(
            "\\b(?:(over|more than|exceeding)\\s+)?(?:(?:(?:" + AMOUNT + ")\\s*(?:-|to)\\s*)?(" + AMOUNT
                    + ")\\s*(?:\\+|plus)?[\\s-]*|(several|many|multiple|some|a few|few)\\s+"
                    + "|(an?)\\s+(?=decade|(?:year|month)\\s+of\\b))(decade|year|yr|month|mo)s?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final List<String> MONTHS = List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep",
            "oct", "nov", "dec");
    private static final Pattern MONTH = Pattern.compile("\\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may"
            + "|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\.?,?\\s+(\\d{4})\\b"
            + "|\\b(\\d{4})-(\\d{2})\\b|\\b(\\d{1,2})/(\\d{4})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern YEAR = Pattern.compile("(?<![\\p{L}\\d.,])(?:19|20)\\d{2}(?![\\p{L}\\d%]|[.,]\\d)");
    private static final Pattern NUMBER = Pattern.compile("(?<![\\p{L}\\d.,])(\\d[\\d,]*(?:\\.\\d+)?)"
            + "(k|m)?(?![\\p{L}\\d])\\s*(%|percent\\b)?|\\b(dozens|hundreds|thousands|millions|"
            + String.join("|", VALUES.keySet()) + ")\\b(\\s+percent\\b)?", Pattern.CASE_INSENSITIVE);

    private Quantities() {
    }

    static List<Duration> durations(String text) {
        List<Duration> found = new ArrayList<>();
        Matcher matcher = DURATION.matcher(text);
        while (matcher.find()) {
            String unit = matcher.group(5).toLowerCase(Locale.ROOT);
            BigDecimal months = BigDecimal.valueOf(unit.equals("decade") ? 120 : unit.startsWith("y") ? 12 : 1);
            BigDecimal amount = matcher.group(3) != null ? null
                    : matcher.group(4) != null ? BigDecimal.ONE : amount(matcher.group(2));
            found.add(new Duration(amount == null ? null : amount.multiply(months), matcher.group(1) != null,
                    matcher.group().strip(), matcher.start(), matcher.end()));
        }
        return found;
    }

    private static BigDecimal amount(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.equals("one") ? BigDecimal.ONE
                : VALUES.containsKey(lower) ? BigDecimal.valueOf(VALUES.get(lower)) : new BigDecimal(lower);
    }

    /** The text without the durations, at the same length, so that they are not read as numbers too. */
    static String withoutDurations(String text) {
        return DURATION.matcher(text).replaceAll(match -> " ".repeat(match.group().length()));
    }

    static String withoutDates(String text) {
        String rest = MONTH.matcher(text).replaceAll(match -> " ".repeat(match.group().length()));
        return YEAR.matcher(rest).replaceAll(match -> " ".repeat(match.group().length()));
    }

    /** "June 2025", "2025-06" and "06/2025". */
    static Set<YearMonth> months(String text) {
        Set<YearMonth> found = new LinkedHashSet<>();
        Matcher matcher = MONTH.matcher(text);
        while (matcher.find()) {
            try {
                if (matcher.group(1) != null) {
                    found.add(YearMonth.of(Integer.parseInt(matcher.group(2)),
                            MONTHS.indexOf(matcher.group(1).substring(0, 3).toLowerCase(Locale.ROOT)) + 1));
                } else if (matcher.group(3) != null) {
                    found.add(YearMonth.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4))));
                } else {
                    found.add(YearMonth.of(Integer.parseInt(matcher.group(6)), Integer.parseInt(matcher.group(5))));
                }
            } catch (DateTimeException e) {
                // 24/2025 is not a month. It is not removed as a date either way, only not supported by one.
                found.add(YearMonth.of(0, 1));
            }
        }
        return found;
    }

    /** Years on their own, such as 2025, not those of {@link #months}. */
    static Set<Integer> years(String text) {
        Set<Integer> found = new LinkedHashSet<>();
        Matcher matcher = YEAR.matcher(MONTH.matcher(text).replaceAll(" "));
        while (matcher.find()) {
            found.add(Integer.parseInt(matcher.group()));
        }
        return found;
    }

    /** Every other number, in one form: 1,200 and 1.2k are "1200", forty percent is "40%". */
    static Set<String> numbers(String text) {
        Set<String> found = new LinkedHashSet<>();
        Matcher matcher = NUMBER.matcher(text);
        while (matcher.find()) {
            if (matcher.group(1) != null) {
                BigDecimal value = new BigDecimal(matcher.group(1).replace(",", ""));
                if (matcher.group(2) != null) {
                    value = value.multiply(BigDecimal.valueOf(matcher.group(2).equalsIgnoreCase("k") ? 1_000
                            : 1_000_000));
                }
                found.add(plain(value) + (matcher.group(3) != null ? "%" : ""));
            } else {
                String word = matcher.group(4).toLowerCase(Locale.ROOT);
                found.add((VALUES.containsKey(word) ? VALUES.get(word).toString() : word)
                        + (matcher.group(5) != null ? "%" : ""));
            }
        }
        return found;
    }

    private static String plain(BigDecimal value) {
        return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
    }
}
