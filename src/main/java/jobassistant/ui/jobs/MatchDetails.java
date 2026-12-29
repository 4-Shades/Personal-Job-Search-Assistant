package jobassistant.ui.jobs;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.match.FactorContribution;
import jobassistant.domain.match.JobScore;
import jobassistant.domain.match.ProfileMatch;
import jobassistant.domain.match.RequirementMatch;
import jobassistant.domain.match.ScoreRounding;
import jobassistant.domain.match.StrengthRule;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;

/**
 * The match details as lines of text: missing required items first, whatever the score (SRS-32),
 * then the score with each factor (SRS-69), then each requirement with its evidence (SRS-31) and
 * what else the job states, with "Not stated" marked (SRS-22).
 */
final class MatchDetails {

    private final List<DetailLine> lines = new ArrayList<>();

    private MatchDetails() {
    }

    /** @param score empty while the score is not known; then only what the job states is listed */
    static List<DetailLine> of(Job job, Optional<JobScore> score) {
        if (job.analysisState() != AnalysisState.ANALYZED && job.requirements().isEmpty()) {
            return List.of();
        }
        MatchDetails details = new MatchDetails();
        score.ifPresent(details::addScore);
        details.addRequirements(job, score);
        details.addStated(job);
        return List.copyOf(details.lines);
    }

    private void add(String text) {
        lines.add(DetailLine.of(text));
    }

    private void addScore(JobScore score) {
        score.missingRequired().stream().map(RequirementMatch::requirement).forEach(requirement ->
                lines.add(new DetailLine("Missing " + label(requirement), Optional.of(requirement))));
        add("Score: " + score.result().displayScore() + (score.result().isScorable() ? " of 100" : ""));
        for (FactorContribution part : score.result().contributions()) {
            List<String> reasons = score.breakdown().reasons(part.factor());
            if (part.isExcluded()) {
                add(part.factor().displayName() + ": " + String.join(", ", reasons));
                continue;
            }
            add(part.factor().displayName() + ": value " + decimals(part.value().getAsDouble()) + " x weight "
                    + decimals(part.weightUsed()) + " = " + ScoreRounding.oneDecimal(part.points()) + " points");
            reasons.forEach(reason -> add("    " + reason));
        }
        if (score.result().isScorable() && !score.result().excluded().isEmpty()) {
            add("The weights of the other factors are rescaled to total 1.00.");
        }
    }

    private void addRequirements(Job job, Optional<JobScore> score) {
        Map<JobRequirement, RequirementMatch> matches = score.map(JobScore::matches).orElse(List.of()).stream()
                .collect(Collectors.toMap(RequirementMatch::requirement, Function.identity()));
        job.requirements().stream()
                .sorted(Comparator.comparing((JobRequirement requirement) -> !requirement.required()))
                .forEach(requirement -> addRequirement(requirement, matches.get(requirement)));
    }

    private void addRequirement(JobRequirement requirement, RequirementMatch match) {
        String text = label(requirement);
        String line = Character.toUpperCase(text.charAt(0)) + text.substring(1);
        lines.add(new DetailLine(match == null ? line : line + " - " + switch (match.strength()) {
            case STRONG -> "Strong";
            case PARTIAL -> "Partial";
            case MISSING -> "Missing";
        }, Optional.of(requirement)));
        if (match != null) {
            match.evidence().forEach(found -> add("    Evidence: " + withSource(found.item())));
            match.profile().forEach(found -> add("    Profile: " + describe(found)));
            match.unconfirmed().forEach(found -> add("    Unconfirmed: " + withSource(found.item())
                    + ". Confirm it in the knowledge base to count it."));
        }
    }

    private void addStated(Job job) {
        add("Minimum experience: " + (job.minimumYears().isEmpty() ? JobRow.NOT_STATED
                : job.minimumYears().getAsInt() == 1 ? "1 year" : job.minimumYears().getAsInt() + " years"));
        add("Work arrangement: " + job.arrangement().label());
        add("Deadline: " + job.deadline().map(Object::toString).orElse(JobRow.NOT_STATED));
    }

    /** "required technology: Java 17". */
    private static String label(JobRequirement requirement) {
        return (requirement.required() ? "required " : "preferred ")
                + requirement.category().name().toLowerCase(Locale.ROOT) + ": " + requirement.text();
    }

    private static String withSource(EvidenceItem item) {
        return item.text() + " (" + item.source().display() + ")";
    }

    private static String describe(ProfileMatch found) {
        return StrengthRule.nameOf(found.field()) + ", " + switch (found.field()) {
            case Certification certification -> certification.issuer();
            case Education education -> education.institution();
            case Employment employment -> employment.employer();
        };
    }

    /** Two to four decimals: 0.30, 0.625, 0.3571. */
    private static String decimals(double value) {
        BigDecimal rounded = BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros();
        return rounded.setScale(Math.max(2, rounded.scale()), RoundingMode.UNNECESSARY).toPlainString();
    }
}
