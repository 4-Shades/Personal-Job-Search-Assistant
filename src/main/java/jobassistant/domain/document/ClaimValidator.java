package jobassistant.domain.document;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import jobassistant.domain.document.ClaimProblem.Kind;
import jobassistant.domain.document.Quantities.Duration;
import jobassistant.domain.document.Words.Word;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.match.ExactName;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;

/**
 * Decides whether a claim is supported, without a language model, so that a model cannot approve
 * its own claims (SRS-38, SRS-39, decision 0013).
 *
 * <p>Every linked item must exist and be Verified. Then what can be checked in the text must be in
 * the linked items or the profile: years, certifications, degrees, employers, titles, dates,
 * numbers, names, and words for leading, awards, results and levels of skill. Last, most of the
 * claim's words must occur there. When in doubt the claim is flagged: the user can remove or
 * support it, but an exported false claim cannot be taken back.
 */
public final class ClaimValidator {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String CAPITALIZED = "[\\p{Lu}\\p{N}][\\p{L}\\p{N}.&'-]*";
    private static final Pattern EMPLOYER = Pattern.compile("\\b(?:[Aa]t|(?i:work(?:ed|ing|s)?|employed"
            + "|intern(?:ed|ing|ship)?|job|role|position|freelanced|consulted|contracted)\\s+(?:for|with|by))\\s+"
            + "(?:[Tt]he\\s+)?(" + CAPITALIZED + "(?:\\s+(?:" + CAPITALIZED + "|of|and|&)(?=\\s|$|[,;:.)]))*)");
    private static final String ROLE = "(?:developer|engineer|programmer|architect|analyst|scientist|administrator"
            + "|designer|manager|director|officer|consultant|specialist|intern|lead|tester|technician|coordinator"
            + "|supervisor|assistant|associate|accountant|nurse|teacher|instructor|researcher|writer|editor|founder"
            + "|president|head)";
    private static final Pattern TITLE = Pattern.compile("\\b(?:as|was|am|is|became|promoted to|role of|position of)"
            + "\\s+(?:an?\\s+|the\\s+)?((?:[\\p{L}+#./-]+\\s+){0,4}?" + ROLE + ")\\b"
            + "|^((?:[\\p{L}+#./-]+\\s+){0,3}?" + ROLE + ")(?=\\s+(?:at|with|for|in|on|who|of)\\b|\\s*(?:[,;:.(]|$))", FLAGS);
    private static final Pattern CERTIFIED = Pattern.compile("\\b(?:certif\\w*|licen[sc]ed?|licensure|accredited)\\b",
            FLAGS);
    private static final Pattern CURRENT = Pattern.compile("\\b(?:present|current|currently)\\b", FLAGS);
    private static final Pattern STUDYING = Pattern.compile(
            "\\b(?:pursuing|studying|student|candidate|expected|undergraduate|in progress|working toward\\w*)\\b", FLAGS);
    private static final Pattern DEGREE = Pattern.compile("\\b(?:degree|graduat\\w*|diploma|alumn\\w*)\\b", FLAGS);

    /** The levels of a degree, as a claim states them and as a profile or evidence may write them. */
    private enum Level {
        BACHELOR("(?i:bachelor\\w*|baccalaureate)|B\\.?Sc?\\.?|BS[A-Z]{2,}|A\\.?B|B\\.?A\\.?", ""),
        MASTER("(?i:master'?s|master\\s+of)|M\\.?Sc|M\\.S\\.?|MBA|MS(?=\\s+(?:in|degree))", "|MS|M\\.?A|(?i:master)"),
        DOCTOR("(?i:ph\\.?d|doctorate|doctoral)", "");

        private final Pattern stated;
        private final Pattern held;

        Level(String stated, String alsoHeld) {
            this.stated = Pattern.compile("\\b(?:" + stated + ")(?![\\p{L}\\p{N}])");
            this.held = Pattern.compile("\\b(?:" + stated + alsoHeld + ")(?![\\p{L}\\p{N}])");
        }
    }

    /** Words that raise a claim. Any word of the same group in the evidence, or in a title I held, supports it. */
    private static final List<Pattern> RAISING = Stream.of(
            "led|leads?|leading|leader|leadership|directed|director|spearheaded|chief|head(?:ed)?",
            "manage[sd]?|managing|manager|management|supervis\\w+|overs(?:aw|ee\\w*)",
            "mentor\\w*|coach\\w*|taught|teach\\w*",
            "found(?:ed|er)|co-?found\\w*|pioneer\\w*",
            "award\\w*|won|winn\\w+|prize\\w*|honou?rs?|scholar\\w*",
            "publish\\w*|publication\\w*",
            "patent\\w*",
            // Apart from the next group, so that "proficient" in the evidence does not support "expert".
            "proficien\\w*|skilled",
            "expert\\w*|fluent\\w*|advanced|master(?:y|ed)|native|bilingual",
            "senior|principal",
            "architect\\w*",
            "scalab\\w*|scal(?:ed|ing)|enterprise|production|mission-critical|high-(?:traffic|performance|volume)",
            "nationwide|nationally|worldwide|global\\w*|international\\w*|company-wide",
            "improv\\w*|rais(?:e[sd]?|ing)|increas\\w*|boost\\w*|accelerat\\w*|optimi[sz]\\w*|enhanc\\w*|faster",
            "reduc\\w*|decreas\\w*|saved|saving|cut|lowered|eliminat\\w*",
            "doubl\\w*|tripl\\w*")
            .map(words -> Pattern.compile("(?<![\\p{L}\\p{N}])(?:" + words + ")(?![\\p{L}\\p{N}])", FLAGS)).toList();

    private static final Set<String> COMMON = Set.of(("a an and are as at be been both but by can for from had has have"
            + " i in into is it its me my of on or our that the their them these this through to using use used uses"
            + " via was we were when where which while who with within without so such than then also other various"
            + " built build builds building developed develop developing created create creating implemented implement"
            + " implementing designed design designing wrote write writing written made make worked work working"
            + " including include includes experienced experience skilled proficient familiar knowledge strong solid"
            + " good hands practical professional able ability skills skill years year months month percent new")
            .split(" "));
    private static final Set<String> ABOUT_YEARS = Set.of("total", "background", "relevant", "industry", "employment",
            "career", "commercial", "paid", "over", "more", "nearly", "almost", "about", "around", "least");
    private static final Set<String> MONTH_NAMES = Set.of("january", "february", "march", "april", "may", "june",
            "july", "august", "september", "october", "november", "december");
    private static final Pattern CLAUSE_END = Pattern.compile("[;:()!?\\n]|,(?!\\d)|\\.(?=\\s|$)");
    private static final Pattern COMPANY_FORM = Pattern.compile(
            "[\\s,]+(?:inc|corp|corporation|co|company|ltd|limited|llc|plc|gmbh)\\.?$", FLAGS);

    public ClaimCheck check(Claim claim, ClaimFacts facts) {
        Objects.requireNonNull(facts, "facts");
        List<ClaimProblem> problems = links(claim, facts);
        return new ClaimCheck(claim, problems.isEmpty() ? new Check(claim, facts).run() : problems);
    }

    private static List<ClaimProblem> links(Claim claim, ClaimFacts facts) {
        if (claim.evidence().isEmpty()) {
            return List.of(new ClaimProblem(Kind.NO_EVIDENCE, "No evidence is linked"));
        }
        List<ClaimProblem> problems = new ArrayList<>();
        List<EvidenceItem> linked = claim.evidence().stream().map(facts.evidence()::get).toList();
        if (linked.stream().anyMatch(Objects::isNull)) {
            problems.add(new ClaimProblem(Kind.EVIDENCE_GONE, "Linked evidence was deleted"));
        }
        List<String> unconfirmed = linked.stream().filter(Objects::nonNull).filter(item -> !item.isVerified())
                .map(EvidenceItem::text).sorted().toList();
        if (!unconfirmed.isEmpty()) {
            problems.add(new ClaimProblem(Kind.UNCONFIRMED_EVIDENCE, "Linked evidence is not confirmed: "
                    + String.join("; ", unconfirmed)));
        }
        return problems;
    }

    /** The check of one claim whose links are all Verified. */
    private static final class Check {

        private final String text;
        private final List<String> items;
        private final String evidence;
        private final ClaimFacts facts;
        private final List<Employment> named;
        private final List<Employment> employments;
        private final List<ClaimProblem> problems = new ArrayList<>();

        Check(Claim claim, ClaimFacts facts) {
            this.text = Words.normalize(claim.text());
            this.items = claim.evidence().stream().map(facts.evidence()::get)
                    .map(item -> Words.normalize(item.text())).toList();
            this.evidence = String.join("\n", items);
            this.facts = facts;
            this.named = facts.profile().employments().stream()
                    .filter(employment -> ExactName.in(company(employment.employer()), text)).toList();
            this.employments = named.isEmpty() ? facts.profile().employments() : named;
        }

        List<ClaimProblem> run() {
            years();
            certifications();
            degrees();
            employers();
            titles();
            dates();
            numbers();
            names();
            raising();
            wording();
            return problems;
        }

        private void add(Kind kind, String message) {
            problems.add(new ClaimProblem(kind, message));
        }

        private void years() {
            for (Duration stated : Quantities.durations(text)) {
                List<String> subject = Words.in(clauseAround(stated)).stream().map(Word::lower)
                        .filter(word -> !COMMON.contains(word) && !ABOUT_YEARS.contains(word)
                                && !Character.isDigit(word.charAt(0)) && Quantities.numbers(word).isEmpty())
                        .toList();
                if (items.stream().noneMatch(item -> itemStates(item, stated, subject))
                        && !employedFor(stated, subject)) {
                    add(Kind.YEARS, "Neither the linked evidence nor your employment supports \"" + stated.text()
                            + "\"" + (subject.isEmpty() ? "" : " for " + String.join(" ", subject)));
                }
            }
        }

        private String clauseAround(Duration stated) {
            int from = 0;
            int to = text.length();
            Matcher end = CLAUSE_END.matcher(text);
            while (end.find()) {
                if (end.end() <= stated.start()) {
                    from = end.end();
                } else if (end.start() >= stated.end()) {
                    to = end.start();
                    break;
                }
            }
            return text.substring(from, stated.start()) + " " + text.substring(stated.end(), to);
        }

        private static boolean itemStates(String item, Duration stated, List<String> subject) {
            List<Word> words = Words.in(item);
            return subject.stream().allMatch(word -> Words.anySame(word, words))
                    && Quantities.durations(item).stream().anyMatch(known -> stated.months() == null
                            ? known.text().equalsIgnoreCase(stated.text())
                            : known.months() != null && enough(known.months(), known.over(), stated));
        }

        private static boolean enough(BigDecimal known, boolean knownOver, Duration stated) {
            int compared = known.compareTo(stated.months());
            return compared > 0 || compared == 0 && (!stated.over() || knownOver);
        }

        /** Only jobs whose title or employer names the whole subject count: the profile says no more than that. */
        private boolean employedFor(Duration stated, List<String> subject) {
            if (stated.months() == null) {
                return false;
            }
            List<Employment> about = employments.stream().filter(employment -> {
                List<Word> words = Words.in(Words.normalize(employment.title() + " " + employment.employer()));
                return subject.stream().allMatch(word -> Words.anySame(word, words));
            }).toList();
            return enough(BigDecimal.valueOf(Employment.months(about, facts.today())), false, stated);
        }

        /** The text without the names of certifications I hold, which may contain a word such as Developer. */
        private String withoutHeldCertifications() {
            String rest = text;
            for (Certification held : facts.profile().certifications()) {
                if (held.isValidIn(facts.today())) {
                    rest = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(Words.normalize(held.name()))
                            + "(?![\\p{L}\\p{N}])", FLAGS).matcher(rest).replaceAll(" ");
                }
            }
            return rest;
        }

        private void certifications() {
            if (CERTIFIED.matcher(withoutHeldCertifications()).find() && !CERTIFIED.matcher(evidence).find()) {
                add(Kind.CERTIFICATION, "It states a certification that is not in the linked evidence and not a valid"
                        + " one in your profile");
            }
        }

        private void degrees() {
            boolean studying = STUDYING.matcher(text).find();
            Predicate<Education> counts = education -> studying ? !education.start().isAfter(facts.today())
                    : education.isCompletedBy(facts.today());
            List<String> held = facts.profile().education().stream().filter(counts)
                    .map(education -> Words.normalize(education.qualification())).toList();
            boolean levelStated = false;
            for (Level level : Level.values()) {
                Matcher stated = level.stated.matcher(text);
                if (stated.find()) {
                    levelStated = true;
                    if (!level.held.matcher(evidence).find()
                            && held.stream().noneMatch(name -> level.held.matcher(name).find())) {
                        add(Kind.EDUCATION, "\"" + stated.group() + "\" is not a degree in the linked evidence or a"
                                + " completed one in your profile");
                    }
                }
            }
            if (!levelStated && DEGREE.matcher(text).find() && !DEGREE.matcher(evidence).find() && held.isEmpty()) {
                add(Kind.EDUCATION, "It states a degree that is not in the linked evidence or completed in your"
                        + " profile");
            }
        }

        private void employers() {
            Matcher stated = EMPLOYER.matcher(text);
            while (stated.find()) {
                String name = company(stated.group(1).replaceAll("[.,'-]+$", ""));
                boolean inProfile = Stream.concat(
                        facts.profile().employments().stream().map(Employment::employer),
                        facts.profile().education().stream().map(Education::institution))
                        .map(Check::company)
                        .anyMatch(known -> name.equalsIgnoreCase(known) || startsWith(name, known));
                boolean inEvidence = Pattern.compile("\\b(?i:at|for|with|by)\\s+(?:[Tt]he\\s+)?(?i:"
                        + Pattern.quote(name) + ")(?![\\p{L}\\p{N}]|\\s+\\p{Lu})").matcher(evidence).find();
                if (!inProfile && !inEvidence) {
                    add(Kind.EMPLOYER, "\"" + name + "\" is not an employer in your profile or the linked evidence");
                }
            }
        }

        private static boolean startsWith(String name, String known) {
            return name.toLowerCase(Locale.ROOT).startsWith(known.toLowerCase(Locale.ROOT) + " ");
        }

        /** "Acme" for "Acme Corp". */
        private static String company(String name) {
            return COMPANY_FORM.matcher(Words.normalize(name).strip()).replaceFirst("");
        }

        private void titles() {
            Matcher stated = TITLE.matcher(withoutHeldCertifications());
            while (stated.find()) {
                String title = stated.group(1) != null ? stated.group(1) : stated.group(2);
                if (!ExactName.in(title, evidence)
                        && employments.stream().noneMatch(job -> ExactName.in(title, Words.normalize(job.title())))) {
                    add(Kind.TITLE, "\"" + title + "\" is not a job title in your profile"
                            + (named.isEmpty() ? "" : " for that employer") + " or in the linked evidence");
                }
            }
        }

        private void dates() {
            List<StructuredField> relevant = relevantFields();
            List<String> wrong = new ArrayList<>();
            Set<YearMonth> known = Quantities.months(evidence);
            for (YearMonth month : Quantities.months(text)) {
                if (!known.contains(month) && relevant.stream().noneMatch(field -> month.equals(from(field))
                        || until(field).filter(month::equals).isPresent())) {
                    wrong.add(month.getYear() == 0 ? "a month" : month.toString());
                }
            }
            Set<Integer> knownYears = new LinkedHashSet<>(Quantities.years(evidence));
            known.forEach(month -> knownYears.add(month.getYear()));
            for (int year : Quantities.years(text)) {
                if (!knownYears.contains(year) && relevant.stream().noneMatch(field -> from(field).getYear() <= year
                        && year <= until(field).orElse(facts.today()).getYear())) {
                    wrong.add(Integer.toString(year));
                }
            }
            if (!named.isEmpty() && named.stream().noneMatch(Employment::isOngoing)) {
                Matcher current = CURRENT.matcher(text);
                if (current.find() && !CURRENT.matcher(evidence).find()) {
                    wrong.add("\"" + current.group() + "\"");
                }
            }
            if (!wrong.isEmpty()) {
                add(Kind.DATE, "Not a date in the linked evidence or "
                        + (named.isEmpty() ? "your profile: " : "your profile for that employer: ")
                        + String.join(", ", wrong));
            }
        }

        /** The employers and schools the claim names, or every field when it names none. */
        private List<StructuredField> relevantFields() {
            List<StructuredField> relevant = new ArrayList<>(named);
            facts.profile().fields().stream().filter(field -> switch (field) {
                case Employment employment -> false;
                case Education education -> ExactName.in(Words.normalize(education.institution()), text)
                        || ExactName.in(Words.normalize(education.qualification()), text);
                case Certification certification -> ExactName.in(Words.normalize(certification.name()), text);
            }).forEach(relevant::add);
            return relevant.isEmpty() ? facts.profile().fields() : relevant;
        }

        private static YearMonth from(StructuredField field) {
            return switch (field) {
                case Employment employment -> employment.start();
                case Education education -> education.start();
                case Certification certification -> certification.issued();
            };
        }

        private static Optional<YearMonth> until(StructuredField field) {
            return switch (field) {
                case Employment employment -> employment.end();
                case Education education -> education.end();
                case Certification certification -> certification.expires();
            };
        }

        private void numbers() {
            // A year or duration in the evidence may be written as a plain number in the claim, so keep them there.
            Set<String> known = Quantities.numbers(evidence);
            for (String number : Quantities.numbers(Quantities.withoutDates(Quantities.withoutDurations(text)))) {
                if (!known.contains(number)) {
                    add(Kind.NUMBER, "The number " + number + " is not in the linked evidence");
                }
            }
        }

        private void names() {
            String support = support();
            Set<String> unknown = new LinkedHashSet<>();
            String rest = Quantities.withoutDates(text);
            for (Word word : Words.in(rest)) {
                if (looksLikeName(word, rest) && !supported(word.text(), support)) {
                    unknown.add(word.text());
                }
            }
            facts.watchedNames().stream().map(Words::normalize).sorted()
                    .filter(name -> ExactName.in(name, text) && !supported(name, support))
                    .filter(name -> unknown.stream().noneMatch(name::equalsIgnoreCase))
                    .forEach(unknown::add);
            if (!unknown.isEmpty()) {
                add(Kind.NAME, unknown.stream().map(name -> "\"" + name + "\"").collect(Collectors.joining(", "))
                        + (unknown.size() == 1 ? " is" : " are") + " not in the linked evidence or your profile");
            }
        }

        private static boolean supported(String name, String support) {
            return ExactName.in(name, support)
                    || name.length() > 3 && name.endsWith("s") && ExactName.in(name.substring(0, name.length() - 1), support)
                    || ExactName.in(name + "s", support);
        }

        /** A capital inside a word (AWS, JavaScript), a letter with a digit (S3), or a capital inside a sentence. */
        private static boolean looksLikeName(Word word, String text) {
            String name = word.text();
            if (name.equals("I") || name.startsWith("I'") || MONTH_NAMES.contains(word.lower())
                    || name.chars().noneMatch(Character::isLetter)
                    || Character.isDigit(name.charAt(0)) && !Quantities.numbers(name).isEmpty()) {
                return false;
            }
            boolean inside = name.chars().skip(1).anyMatch(c -> Character.isUpperCase(c) || Character.isDigit(c));
            return inside || Character.isUpperCase(name.charAt(0)) && !startsSentence(word.start(), text);
        }

        private static boolean startsSentence(int start, String text) {
            String before = text.substring(0, start).replaceAll("[ \"'(*-]+$", "");
            return before.isEmpty() || ".!?:;\n".indexOf(before.charAt(before.length() - 1)) >= 0;
        }

        /** The linked evidence and the names in the profile. */
        private String support() {
            return evidence + "\n" + facts.profile().fields().stream().map(field -> switch (field) {
                case Employment employment -> employment.employer() + "\n" + employment.title();
                case Education education -> education.institution() + "\n" + education.qualification();
                case Certification certification -> certification.isValidIn(facts.today())
                        ? certification.name() + "\n" + certification.issuer() : "";
            }).map(Words::normalize).collect(Collectors.joining("\n"));
        }

        private void raising() {
            String support = evidence + "\n" + employments.stream().map(job -> Words.normalize(job.title()))
                    .collect(Collectors.joining("\n"));
            Set<String> found = new LinkedHashSet<>();
            for (Pattern group : RAISING) {
                Matcher stated = group.matcher(text);
                if (stated.find() && !group.matcher(support).find()) {
                    found.add("\"" + stated.group() + "\"");
                }
            }
            if (!found.isEmpty()) {
                add(Kind.UNSUPPORTED, "The linked evidence does not say " + String.join(" or ", found));
            }
        }

        private void wording() {
            List<Word> support = Words.in(support());
            Set<String> content = Words.in(Quantities.withoutDates(Quantities.withoutDurations(text))).stream()
                    .map(Word::lower).filter(word -> !COMMON.contains(word) && !Character.isDigit(word.charAt(0)))
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            List<String> missing = content.stream().filter(word -> !Words.anySame(word, support)).toList();
            if (missing.size() * 2 > content.size()) {
                add(Kind.WORDING, "Most of it is not in the linked evidence: " + String.join(", ", missing));
            }
        }
    }
}
