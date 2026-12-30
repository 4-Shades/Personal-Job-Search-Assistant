package jobassistant.domain.document;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/** Dates as documents show them: "Jun 2025 – Mar 2026". Always in English, like the documents. */
final class DateText {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private DateText() {
    }

    static String month(YearMonth month) {
        return MONTH.format(month);
    }

    static String period(YearMonth start, Optional<YearMonth> end) {
        return month(start) + " – " + end.map(DateText::month).orElse("Present");
    }
}
