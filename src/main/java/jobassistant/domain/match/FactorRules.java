package jobassistant.domain.match;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.JobTargets;

/**
 * Turns what a job asks for and what the candidate has into the five factor values (SRS 2.2.4,
 * decision 0012). A factor the job says nothing about is excluded (SRS-28).
 *
 * <ul>
 *   <li>S and T: the covered share of the skills and of the technologies. Strong covers fully,
 *       Partial half, and a preferred item weighs half as much as a required one. An item listed
 *       as both counts in T only.</li>
 *   <li>A missing item that is only another way to read a missing qualification, technology or skill
 *       lowers the score once, there: "AWS" where the job asks for "AWS Certified Developer" and
 *       names AWS nowhere else.</li>
 *   <li>E: the average of the stated years and the qualifications.</li>
 *   <li>P: the fit of the best-matching Verified project.</li>
 *   <li>C: the average of role, location and work arrangement, for those both the job and the
 *       targets state (SRS-30).</li>
 * </ul>
 */
public final class FactorRules {

    private static final double PREFERRED_WEIGHT = 0.5;
    private static final String NOT_STATED = "Excluded: not stated in job";
    private static final String NO_TARGETS = "Excluded: you have not set any targets in your profile";
    private static final String COUNTED_ELSEWHERE = "Excluded: what it asks for is counted in another factor";
    private static final Set<String> SMALL_WORDS = Set.of("a", "an", "and", "at", "for", "in", "of", "or", "the", "to");

    /** Qualifications before technologies before skills, and required before preferred. */
    private static final Comparator<RequirementMatch> COUNTED_FIRST = Comparator
            .comparing((RequirementMatch match) -> switch (match.requirement().category()) {
                case QUALIFICATION -> 0;
                case TECHNOLOGY -> 1;
                case SKILL -> 2;
            }).thenComparing(match -> !match.requirement().required());

    private final Map<Factor, List<String>> reasons = new EnumMap<>(Factor.class);
    private final FactorValues.Builder values = FactorValues.builder();

    private FactorRules() {
    }

    /**
     * @param matches  the job's requirements with their evidence
     * @param projects the Verified projects compared with {@link #role}
     * @param today    the current month, for employment that is ongoing
     */
    public static FactorBreakdown evaluate(Job job, List<RequirementMatch> matches, List<ProjectFit> projects,
            CandidateProfile profile, JobTargets targets, YearMonth today) {
        FactorRules rules = new FactorRules();
        Map<RequirementMatch, RequirementMatch> repeats = repeats(job, matches);
        rules.coverage(matches, repeats);
        rules.experience(job, matches, repeats, profile, today);
        rules.projects(job, projects);
        rules.career(job, targets);
        return new FactorBreakdown(rules.values.build(), rules.reasons);
    }

    /** The role as text to compare projects with: title, skills and technologies. Empty when none is stated. */
    public static Optional<String> role(Job job) {
        String asked = job.requirements().stream()
                .filter(requirement -> requirement.category() != RequirementCategory.QUALIFICATION)
                .map(JobRequirement::text).distinct().collect(Collectors.joining(", "));
        String role = Stream.of(job.title().orElse(""), asked).filter(part -> !part.isEmpty())
                .collect(Collectors.joining(": "));
        return role.isEmpty() ? Optional.empty() : Optional.of(role);
    }

    private void set(Factor factor, OptionalDouble value, List<String> why) {
        if (value.isPresent()) {
            values.value(factor, value.getAsDouble());
        } else {
            values.notStated(factor);
        }
        reasons.put(factor, why);
    }

    private void exclude(Factor factor, String why) {
        set(factor, OptionalDouble.empty(), List.of(why));
    }

    /** Each missing item that repeats another missing one, with the item that is counted instead. */
    private static Map<RequirementMatch, RequirementMatch> repeats(Job job, List<RequirementMatch> matches) {
        List<RequirementMatch> missing = matches.stream().filter(match -> match.strength() == MatchStrength.MISSING)
                .distinct().toList();
        Map<RequirementMatch, RequirementMatch> repeats = new HashMap<>();
        for (RequirementMatch match : missing) {
            String text = match.requirement().text();
            List<RequirementMatch> wider = missing.stream().filter(other -> name(other).length() > name(match).length()
                    && ExactName.in(text, other.requirement().text())).toList();
            String rest = job.description();
            for (RequirementMatch other : wider) {
                rest = without(other.requirement().text(), rest);
            }
            if (!wider.isEmpty() && !ExactName.in(text, rest)) {
                repeats.put(match, wider.stream().min(COUNTED_FIRST).orElseThrow());
            } else {
                missing.stream().filter(other -> name(other).equals(name(match))).min(COUNTED_FIRST)
                        .filter(first -> !first.equals(match)).ifPresent(first -> repeats.put(match, first));
            }
        }
        // "REST" is counted with "REST API design", not with "REST API", which is itself a repeat.
        repeats.replaceAll((match, counted) -> {
            RequirementMatch last = counted;
            while (repeats.containsKey(last)) {
                last = repeats.get(last);
            }
            return last;
        });
        return repeats;
    }

    private static String without(String name, String text) {
        String words = Arrays.stream(name.strip().split("\\s+")).map(Pattern::quote).collect(Collectors.joining("\\s+"));
        return Pattern.compile(words, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text).replaceAll(" ");
    }

    private void coverage(List<RequirementMatch> matches, Map<RequirementMatch, RequirementMatch> repeats) {
        List<RequirementMatch> skills = in(matches, RequirementCategory.SKILL);
        List<RequirementMatch> technologies = in(matches, RequirementCategory.TECHNOLOGY);
        Set<String> technologyNames = names(technologies);
        Set<String> requiredSkills = names(skills.stream().filter(match -> match.requirement().required()).toList());
        cover(Factor.SKILLS, skills.stream().filter(match -> !technologyNames.contains(name(match))).toList(),
                Set.of(), repeats);
        cover(Factor.TECHNOLOGY, technologies, requiredSkills, repeats);
    }

    /** @param alsoRequired names that count as required although this category lists them as preferred */
    private void cover(Factor factor, List<RequirementMatch> asked, Set<String> alsoRequired,
            Map<RequirementMatch, RequirementMatch> repeats) {
        List<RequirementMatch> matches = asked.stream().filter(match -> !repeats.containsKey(match)).toList();
        if (matches.isEmpty()) {
            exclude(factor, asked.isEmpty() ? NOT_STATED : COUNTED_ELSEWHERE);
            return;
        }
        Set<RequirementMatch> forRequired = repeats.entrySet().stream()
                .filter(repeat -> repeat.getKey().requirement().required()).map(Map.Entry::getValue)
                .collect(Collectors.toSet());
        double covered = 0;
        double total = 0;
        for (RequirementMatch match : matches) {
            double weight = match.requirement().required() || alsoRequired.contains(name(match))
                    || forRequired.contains(match) ? 1 : PREFERRED_WEIGHT;
            covered += weight * credit(match);
            total += weight;
        }
        List<String> why = new ArrayList<>(List.of(count(matches)));
        asked.stream().filter(repeats::containsKey).map(match -> "Not counted again: " + match.requirement().text()
                + ", missing with " + repeats.get(match).requirement().text()).forEach(why::add);
        set(factor, OptionalDouble.of(covered / total), why);
    }

    private void experience(Job job, List<RequirementMatch> matches, Map<RequirementMatch, RequirementMatch> repeats,
            CandidateProfile profile, YearMonth today) {
        List<Double> parts = new ArrayList<>();
        List<String> why = new ArrayList<>();
        if (job.minimumYears().isPresent()) {
            int asked = job.minimumYears().getAsInt();
            int months = Employment.months(profile.employments(), today);
            parts.add(asked == 0 ? 1.0 : Math.min(1.0, months / (12.0 * asked)));
            // Rounded down, so that "3.0 of 3 years" is never shown for less than 3.
            why.add(asked == 0 ? "No minimum years of employment" : BigDecimal.valueOf(months)
                    .divide(BigDecimal.valueOf(12), 1, RoundingMode.DOWN) + " of " + asked
                    + (asked == 1 ? " year" : " years") + " of employment");
        }
        List<RequirementMatch> qualifications = in(matches, RequirementCategory.QUALIFICATION).stream()
                .filter(match -> !repeats.containsKey(match)).toList();
        for (RequirementMatch match : qualifications) {
            parts.add(credit(match));
        }
        if (!qualifications.isEmpty()) {
            why.add("Qualifications: " + count(qualifications));
        }
        if (parts.isEmpty()) {
            exclude(Factor.EXPERIENCE, NOT_STATED);
        } else {
            set(Factor.EXPERIENCE, average(parts), why);
        }
    }

    private void projects(Job job, List<ProjectFit> projects) {
        if (role(job).isEmpty()) {
            exclude(Factor.PROJECTS, NOT_STATED);
            return;
        }
        Optional<ProjectFit> best = projects.stream().max(Comparator.comparingDouble(ProjectFit::similarity));
        set(Factor.PROJECTS, OptionalDouble.of(best.map(ProjectFit::relevance).orElse(0.0)),
                List.of(best.map(fit -> "Best-matching project: " + fit.project().text())
                        .orElse("No Verified project in your evidence")));
    }

    private void career(Job job, JobTargets targets) {
        if (targets.equals(JobTargets.none())) {
            exclude(Factor.CAREER, NO_TARGETS);
            return;
        }
        List<Double> parts = new ArrayList<>();
        List<String> why = new ArrayList<>();
        if (!targets.roles().isEmpty() && job.title().isPresent()) {
            role(job.title().get(), targets.roles(), parts, why);
        }
        location(job, targets, parts, why);
        if (!targets.arrangements().isEmpty() && job.arrangement() != WorkArrangement.NOT_STATED) {
            boolean wanted = targets.arrangements().contains(job.arrangement());
            parts.add(wanted ? 1.0 : 0.0);
            why.add(wanted ? "Work arrangement: " + job.arrangement().label() + " is one of your targets"
                    : "Work arrangement mismatch: " + job.arrangement().label() + " is not one of your targets ("
                            + targets.arrangements().stream().map(WorkArrangement::label)
                                    .collect(Collectors.joining(", ")) + ")");
        }
        if (parts.isEmpty()) {
            exclude(Factor.CAREER, NOT_STATED);
        } else {
            set(Factor.CAREER, average(parts), why);
        }
    }

    /** By shared words, not similarity: the model finds Frontend and Backend Developer nearly the same (0.89). */
    private static void role(String title, List<String> roles, List<Double> parts, List<String> why) {
        Set<String> titleWords = words(title);
        String best = roles.getFirst();
        double bestFit = -1;
        for (String role : roles) {
            Set<String> wanted = words(role);
            double fit = wanted.isEmpty() || wanted.stream().noneMatch(titleWords::contains) ? 0
                    : titleWords.containsAll(wanted) ? 1 : 0.5;
            if (fit > bestFit) {
                best = role;
                bestFit = fit;
            }
        }
        parts.add(bestFit);
        why.add(bestFit == 1 ? "Role: " + title + " matches your target " + best
                : bestFit > 0 ? "Role: " + title + " partly matches your target " + best
                : "Role mismatch: " + title + " is not one of your targets (" + String.join(", ", roles) + ")");
    }

    private static void location(Job job, JobTargets targets, List<Double> parts, List<String> why) {
        if (targets.locations().isEmpty()) {
            return;
        }
        boolean remoteJob = job.arrangement() == WorkArrangement.REMOTE;
        if (remoteJob && targets.locations().stream().anyMatch("Remote"::equalsIgnoreCase)) {
            parts.add(1.0);
            why.add("Location: the job is remote, one of your targets");
        } else if (job.location().isPresent()) {
            String place = job.location().get();
            Optional<String> target = targets.locations().stream().filter(name -> ExactName.in(name, place))
                    .findFirst();
            parts.add(target.isPresent() ? 1.0 : 0.0);
            why.add(target.map(name -> "Location: " + place + " matches your target " + name)
                    .orElse("Location mismatch: " + place + " is not one of your targets ("
                            + String.join(", ", targets.locations()) + ")"));
        }
    }

    /** "Senior Back-End Developer" is senior, backend, developer. */
    private static Set<String> words(String text) {
        String joined = text.toLowerCase(Locale.ROOT).replaceAll("\\b(back|front|full)[\\s-]+(end|stack)\\b", "$1$2");
        return Arrays.stream(joined.split("[^\\p{L}\\p{N}+#]+"))
                .filter(word -> !word.isEmpty() && !SMALL_WORDS.contains(word))
                .collect(Collectors.toSet());
    }

    private static OptionalDouble average(List<Double> parts) {
        return parts.stream().mapToDouble(Double::doubleValue).average();
    }

    private static double credit(RequirementMatch match) {
        return switch (match.strength()) {
            case STRONG -> 1;
            case PARTIAL -> 0.5;
            case MISSING -> 0;
        };
    }

    private static String count(List<RequirementMatch> matches) {
        Map<MatchStrength, Long> counts = matches.stream()
                .collect(Collectors.groupingBy(RequirementMatch::strength, Collectors.counting()));
        return Arrays.stream(MatchStrength.values())
                .map(strength -> counts.getOrDefault(strength, 0L) + " " + strength.name().toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(", "));
    }

    private static List<RequirementMatch> in(List<RequirementMatch> matches, RequirementCategory category) {
        return matches.stream().filter(match -> match.requirement().category() == category).toList();
    }

    private static Set<String> names(List<RequirementMatch> matches) {
        return matches.stream().map(FactorRules::name).collect(Collectors.toSet());
    }

    private static String name(RequirementMatch match) {
        return Objects.requireNonNull(match, "match").requirement().text().toLowerCase(Locale.ROOT)
                .replaceAll("[\\s-]+", " ");
    }
}
