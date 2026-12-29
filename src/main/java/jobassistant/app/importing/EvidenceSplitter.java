package jobassistant.app.importing;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;

/**
 * Rules that split a document's text into candidate evidence items and profile suggestions
 * (SRS-7, SRS-12). No LLM is used.
 *
 * <ul>
 * <li>Known headings (Experience, Education, Projects, Skills, Certifications and their usual
 * variants) choose the evidence type. Text before the first heading, and under headings such as
 * Summary or References, is not evidence.
 * <li>Each bullet is an item. A line after a bullet continues it unless a blank line comes
 * first, or the bullet ends a sentence and the line starts with a capital.
 * <li>A skills line is split on commas, semicolons and bars.
 * <li>Under Experience and Education, a line with a date range (not a bullet) names an entry and
 * becomes a suggestion. An education entry is also evidence.
 * <li>Contact details (email addresses, web addresses, phone numbers) are never evidence.
 * </ul>
 */
public final class EvidenceSplitter {

    /** The longest evidence text the vault stores. */
    public static final int MAX_ITEM_LENGTH = 4000;

    /** A piece of text that may become an evidence item. */
    public record Candidate(EvidenceType type, String text) {

        public Candidate {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(text, "text");
        }
    }

    /**
     * @param sectionsFound false if no known heading was found, so the text was not split
     */
    public record Split(List<Candidate> candidates, List<StructuredField> suggestions, boolean sectionsFound) {

        public Split {
            candidates = List.copyOf(candidates);
            suggestions = List.copyOf(suggestions);
        }
    }

    private enum Section {
        IGNORED, EDUCATION, EXPERIENCE, PROJECT, SKILL, CERTIFICATION
    }

    private static final Map<String, Section> HEADINGS = headings();

    private static final Pattern BULLET = Pattern.compile("^(?:[\u2022\u25AA\u25E6\u2023\u25CF\u25A0*+\\-\u2013]|\\d{1,2}[.)])\\s+");
    private static final Pattern EMAIL = Pattern.compile("\\S+@\\S+\\.\\S+");
    private static final Pattern WEB = Pattern.compile("(?i)(https?://|www\\.|linkedin\\.com|github\\.com)");
    private static final Pattern PHONE = Pattern.compile("^[+()\\d\\s.\\-]{7,}$");
    private static final Pattern DATE = Pattern.compile("(?i)\\b(?:"
            + "(?<mon>jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?"
            + "|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\.?\\s+(?<my>\\d{4})"
            + "|(?<iy>\\d{4})-(?<im>\\d{1,2})(?!\\d)"
            + "|(?<sm>\\d{1,2})/(?<sy>\\d{4})"
            + "|(?<present>present|current|now|ongoing|today))\\b");
    private static final Pattern RANGE_SEPARATOR = Pattern.compile("(?i)\\s*(?:-|\u2013|\u2014|to|until)\\s*");
    private static final Pattern TRAILING_SEPARATORS = Pattern.compile("[\\s|,;:(\\-\u2013\u2014]+$");
    private static final List<String> PART_SEPARATORS = List.of(", ", " | ", " - ", " \u2013 ", " \u2014 ");
    private static final List<String> MONTHS = List.of(
            "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");

    private EvidenceSplitter() {
    }

    public static Split split(String text) {
        return new Splitting().run(Objects.requireNonNull(text, "text"));
    }

    /** The state of one split. */
    private static final class Splitting {

        private final List<Candidate> candidates = new ArrayList<>();
        private final Set<String> seen = new HashSet<>();
        private final List<StructuredField> suggestions = new ArrayList<>();
        private Section section;
        private boolean sectionsFound;
        private StringBuilder open;

        Split run(String text) {
            for (String raw : text.split("\\R", -1)) {
                line(raw.strip().replaceAll("\\s+", " "));
            }
            flush();
            return new Split(candidates, suggestions, sectionsFound);
        }

        private void line(String line) {
            if (line.isEmpty()) {
                flush();
                return;
            }
            Section heading = HEADINGS.get(normalizeHeading(line));
            if (heading != null) {
                flush();
                section = heading;
                sectionsFound = true;
                return;
            }
            if (section == null || section == Section.IGNORED) {
                return;
            }
            if (EMAIL.matcher(line).find() || WEB.matcher(line).find() || isPhone(line)) {
                return;
            }
            Matcher bullet = BULLET.matcher(line);
            boolean isBullet = bullet.find();
            String content = isBullet ? line.substring(bullet.end()).strip() : line;
            switch (section) {
                case SKILL -> {
                    flush();
                    skills(content).forEach(skill -> add(EvidenceType.SKILL, skill));
                }
                case CERTIFICATION -> {
                    flush();
                    add(EvidenceType.CERTIFICATION, content);
                    certification(content).ifPresent(suggestions::add);
                }
                case EXPERIENCE, EDUCATION -> {
                    Optional<Range> range = isBullet ? Optional.empty() : range(content);
                    if (range.isPresent()) {
                        flush();
                        entry(content, range.get()).ifPresent(suggestions::add);
                        if (section == Section.EDUCATION) {
                            add(EvidenceType.EDUCATION, content);
                        }
                    } else {
                        paragraph(content, isBullet);
                    }
                }
                case PROJECT -> paragraph(content, isBullet);
                case IGNORED -> {
                    // Handled above.
                }
            }
        }

        private void paragraph(String content, boolean isBullet) {
            if (isBullet || open == null || (endsSentence(open) && Character.isUpperCase(content.charAt(0)))) {
                flush();
                open = new StringBuilder(content);
            } else {
                open.append(' ').append(content);
            }
        }

        private void flush() {
            if (open != null) {
                EvidenceType type = switch (section) {
                    case EDUCATION -> EvidenceType.EDUCATION;
                    case PROJECT -> EvidenceType.PROJECT;
                    default -> EvidenceType.EXPERIENCE;
                };
                chunks(open.toString()).forEach(chunk -> add(type, chunk));
                open = null;
            }
        }

        private void add(EvidenceType type, String text) {
            String stripped = text.strip();
            if (stripped.length() >= 2 && seen.add(type + "|" + stripped.toLowerCase(Locale.ROOT))) {
                candidates.add(new Candidate(type, stripped));
            }
        }

        /** Entry suggestion from "Title, Employer" or "Title at Employer" before a date range. */
        private Optional<StructuredField> entry(String line, Range range) {
            Optional<String[]> parts = parts(line.substring(0, range.startIndex()), false);
            if (parts.isEmpty()) {
                return Optional.empty();
            }
            String first = parts.get()[0];
            String second = parts.get()[1];
            try {
                return Optional.of(section == Section.EDUCATION
                        ? new Education(second, first, range.start(), range.end())
                        : new Employment(second, first, range.start(), range.end()));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        }
    }

    private record Token(int start, int end, YearMonth month) {

        boolean isPresent() {
            return month == null;
        }
    }

    private record Range(int startIndex, YearMonth start, Optional<YearMonth> end) {
    }

    /** Seven or more digits with only phone punctuation, and not a year range such as 2021 - 2025. */
    private static boolean isPhone(String line) {
        return PHONE.matcher(line).matches()
                && line.chars().filter(Character::isDigit).count() >= 7
                && !line.matches("\\d{4}\\s*[-\u2013\u2014]\\s*\\d{4}");
    }

    private static boolean endsSentence(StringBuilder text) {
        char last = text.charAt(text.length() - 1);
        return last == '.' || last == '!' || last == '?' || last == ':';
    }

    private static List<String> skills(String line) {
        String list = line;
        int colon = line.indexOf(':');
        if (colon > 0 && colon <= 30 && line.substring(0, colon).matches("[^,;|]+")) {
            list = line.substring(colon + 1);
        }
        List<String> skills = new ArrayList<>();
        for (String part : list.split("[,;|\u2022\u00B7]")) {
            if (!part.isBlank()) {
                skills.add(part.strip());
            }
        }
        return skills;
    }

    private static Optional<StructuredField> certification(String line) {
        List<Token> dates = tokens(line).stream().filter(token -> !token.isPresent()).toList();
        if (dates.isEmpty()) {
            return Optional.empty();
        }
        Token issued = dates.get(0);
        Optional<YearMonth> expires = Optional.empty();
        if (dates.size() > 1) {
            String between = line.substring(issued.end(), dates.get(1).start()).toLowerCase(Locale.ROOT);
            if (between.contains("expir") || between.contains("until")) {
                expires = Optional.of(dates.get(1).month());
            }
        }
        Optional<String[]> parts = parts(line.substring(0, issued.start()), true);
        if (parts.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Certification(parts.get()[0], parts.get()[1], issued.month(), expires));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Two non-blank parts, split at " at " or a separator: the first one, or for certifications the last. */
    private static Optional<String[]> parts(String text, boolean lastSeparator) {
        String trimmed = TRAILING_SEPARATORS.matcher(text).replaceAll("").strip();
        int at = trimmed.toLowerCase(Locale.ROOT).indexOf(" at ");
        if (!lastSeparator && at > 0) {
            return two(trimmed.substring(0, at), trimmed.substring(at + 4));
        }
        int best = -1;
        String chosen = null;
        for (String separator : PART_SEPARATORS) {
            int index = lastSeparator ? trimmed.lastIndexOf(separator) : trimmed.indexOf(separator);
            if (index > 0 && (best < 0 || (lastSeparator ? index > best : index < best))) {
                best = index;
                chosen = separator;
            }
        }
        if (chosen == null) {
            return Optional.empty();
        }
        return two(trimmed.substring(0, best), trimmed.substring(best + chosen.length()));
    }

    private static Optional<String[]> two(String first, String second) {
        String a = first.strip();
        String b = second.strip();
        return a.isEmpty() || b.isEmpty() ? Optional.empty() : Optional.of(new String[] {a, b});
    }

    private static Optional<Range> range(String line) {
        List<Token> tokens = tokens(line);
        for (int i = 0; i + 1 < tokens.size(); i++) {
            Token from = tokens.get(i);
            Token to = tokens.get(i + 1);
            if (!from.isPresent()
                    && RANGE_SEPARATOR.matcher(line.substring(from.end(), to.start())).matches()) {
                return Optional.of(new Range(from.start(), from.month(),
                        to.isPresent() ? Optional.empty() : Optional.of(to.month())));
            }
        }
        return Optional.empty();
    }

    private static List<Token> tokens(String line) {
        List<Token> tokens = new ArrayList<>();
        Matcher matcher = DATE.matcher(line);
        while (matcher.find()) {
            if (matcher.group("present") != null) {
                tokens.add(new Token(matcher.start(), matcher.end(), null));
                continue;
            }
            int year;
            int month;
            if (matcher.group("mon") != null) {
                year = Integer.parseInt(matcher.group("my"));
                month = MONTHS.indexOf(matcher.group("mon").substring(0, 3).toLowerCase(Locale.ROOT)) + 1;
            } else if (matcher.group("iy") != null) {
                year = Integer.parseInt(matcher.group("iy"));
                month = Integer.parseInt(matcher.group("im"));
            } else {
                year = Integer.parseInt(matcher.group("sy"));
                month = Integer.parseInt(matcher.group("sm"));
            }
            if (month >= 1 && month <= 12) {
                tokens.add(new Token(matcher.start(), matcher.end(), YearMonth.of(year, month)));
            }
        }
        return tokens;
    }

    /** Splits text longer than {@link #MAX_ITEM_LENGTH} at sentence ends, or at a space. */
    private static List<String> chunks(String text) {
        List<String> chunks = new ArrayList<>();
        String rest = text.strip();
        while (rest.length() > MAX_ITEM_LENGTH) {
            int cut = rest.lastIndexOf(". ", MAX_ITEM_LENGTH - 1);
            if (cut < MAX_ITEM_LENGTH / 2) {
                int space = rest.lastIndexOf(' ', MAX_ITEM_LENGTH);
                cut = space > 0 ? space - 1 : MAX_ITEM_LENGTH - 1;
            }
            chunks.add(rest.substring(0, cut + 1).strip());
            rest = rest.substring(cut + 1).strip();
        }
        if (!rest.isEmpty()) {
            chunks.add(rest);
        }
        return chunks;
    }

    private static String normalizeHeading(String line) {
        String text = line.toLowerCase(Locale.ROOT).replace("&", "and");
        while (text.endsWith(":")) {
            text = text.substring(0, text.length() - 1).strip();
        }
        return text;
    }

    private static Map<String, Section> headings() {
        Map<String, Section> map = new java.util.HashMap<>();
        put(map, Section.EXPERIENCE, "experience", "work experience", "professional experience", "employment",
                "employment history", "work history", "internship", "internships", "on-the-job training",
                "on the job training", "ojt", "duties and responsibilities", "duties", "responsibilities", "tasks",
                "tasks performed", "accomplishments", "achievements");
        put(map, Section.EDUCATION, "education", "educational background", "academic background");
        put(map, Section.PROJECT, "projects", "personal projects", "academic projects");
        put(map, Section.SKILL, "skills", "technical skills", "skills learned", "skills acquired", "core skills",
                "competencies", "tools and technologies", "technologies");
        put(map, Section.CERTIFICATION, "certifications", "certificates", "certification", "licenses",
                "licenses and certifications", "certifications and licenses", "trainings and certifications");
        put(map, Section.IGNORED, "summary", "professional summary", "objective", "career objective", "profile",
                "about me", "references", "contact", "contact information", "personal information",
                "personal details", "hobbies", "interests", "introduction", "acknowledgment", "acknowledgement");
        return Map.copyOf(map);
    }

    private static void put(Map<String, Section> map, Section section, String... names) {
        for (String name : names) {
            map.put(name, section);
        }
    }
}
