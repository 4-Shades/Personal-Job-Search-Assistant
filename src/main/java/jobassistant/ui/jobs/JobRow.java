package jobassistant.ui.jobs;

import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.DuplicateFlag;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.match.EvidenceMatch;
import jobassistant.domain.match.RequirementMatch;

/**
 * One job in the Jobs table: the SRS-17 fields as text, with "Not stated" for what the job does not
 * state (SRS-22), and its open possible-duplicate flags (SRS-19).
 *
 * @param zone the user's time zone, for the date found
 */
public record JobRow(Job job, List<DuplicateFlag> flags, ZoneId zone) {

    static final String NOT_STATED = "Not stated";

    public JobRow {
        Objects.requireNonNull(job, "job");
        flags = List.copyOf(flags);
        Objects.requireNonNull(zone, "zone");
    }

    public String title() {
        return job.title().orElse(NOT_STATED);
    }

    public String company() {
        return job.company().orElse(NOT_STATED);
    }

    public String location() {
        return job.location().orElse(NOT_STATED);
    }

    public String deadline() {
        return job.deadline().map(LocalDate::toString).orElse(NOT_STATED);
    }

    public String found() {
        return found(job, zone);
    }

    public String source() {
        return job.source();
    }

    public String url() {
        return job.url().map(URI::toString).orElse(NOT_STATED);
    }

    /** Where the job is in requirement extraction (SRS-21, SRS-23). */
    public String analysis() {
        return switch (job.analysisState()) {
            case NOT_ANALYZED -> "Not analyzed";
            case ANALYZED -> "Analyzed";
            case NEEDS_REVIEW -> "Needs review";
        };
    }

    /**
     * What the analysis found, one line each, with "Not stated" marked. Empty until analyzed.
     *
     * @param matches the evidence for each requirement (SRS-31), or empty while it is not known
     */
    public List<String> details(List<RequirementMatch> matches) {
        if (job.analysisState() != AnalysisState.ANALYZED) {
            return List.of();
        }
        Map<JobRequirement, RequirementMatch> byRequirement = matches.stream()
                .collect(Collectors.toMap(RequirementMatch::requirement, Function.identity()));
        List<String> lines = new ArrayList<>();
        job.requirements().stream()
                .sorted(Comparator.comparing((JobRequirement requirement) -> !requirement.required()))
                .forEach(requirement -> addRequirement(lines, requirement, byRequirement.get(requirement)));
        lines.add("Minimum experience: " + (job.minimumYears().isEmpty() ? NOT_STATED
                : job.minimumYears().getAsInt() == 1 ? "1 year" : job.minimumYears().getAsInt() + " years"));
        lines.add("Work arrangement: " + switch (job.arrangement()) {
            case ONSITE -> "On-site";
            case HYBRID -> "Hybrid";
            case REMOTE -> "Remote";
            case NOT_STATED -> NOT_STATED;
        });
        lines.add("Deadline: " + deadline());
        return List.copyOf(lines);
    }

    private static void addRequirement(List<String> lines, JobRequirement requirement, RequirementMatch match) {
        String line = (requirement.required() ? "Required " : "Preferred ")
                + requirement.category().name().toLowerCase(Locale.ROOT) + ": " + requirement.text();
        if (match == null) {
            lines.add(line);
            return;
        }
        lines.add(line + " - " + switch (match.strength()) {
            case STRONG -> "Strong";
            case PARTIAL -> "Partial";
            case MISSING -> "Missing";
        });
        match.evidence().forEach(found -> lines.add("    Evidence: " + withSource(found)));
        match.unconfirmed().forEach(found -> lines.add("    Unconfirmed: " + withSource(found)
                + ". Confirm it in the knowledge base to count it."));
    }

    private static String withSource(EvidenceMatch found) {
        return found.item().text() + " (" + found.item().source().display() + ")";
    }

    /** The first open flag, which "Not a duplicate" and "Merge" act on. */
    public Optional<DuplicateFlag> firstFlag() {
        return flags.stream().findFirst();
    }

    /** Empty when the job is not flagged. */
    public String flag() {
        if (flags.isEmpty()) {
            return "";
        }
        String text = "Possible duplicate of " + label(flags.getFirst().of(), zone);
        return flags.size() == 1 ? text : text + " and " + (flags.size() - 1) + " more";
    }

    /** "Java Developer at Acme Corp, found 2026-12-30": enough to tell jobs apart in a message. */
    static String label(Job job, ZoneId zone) {
        String title = job.title().orElse("Untitled job");
        String company = job.company().map(name -> " at " + name).orElse("");
        return title + company + ", found " + found(job, zone);
    }

    private static String found(Job job, ZoneId zone) {
        return LocalDate.ofInstant(job.discoveredAt(), zone).toString();
    }
}
