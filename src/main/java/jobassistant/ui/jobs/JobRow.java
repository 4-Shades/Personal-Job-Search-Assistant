package jobassistant.ui.jobs;

import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.DuplicateFlag;
import jobassistant.domain.job.Job;
import jobassistant.domain.match.JobScore;

/**
 * One job in the Jobs table: the SRS-17 fields as text, with "Not stated" for what the job does not
 * state (SRS-22), and its open possible-duplicate flags (SRS-19).
 *
 * @param zone      the user's time zone, for the date found
 * @param match     empty while it is not known, or when the job is not analyzed
 */
public record JobRow(Job job, List<DuplicateFlag> flags, ZoneId zone, Optional<JobScore> match) {

    static final String NOT_STATED = "Not stated";

    public JobRow {
        Objects.requireNonNull(job, "job");
        flags = List.copyOf(flags);
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(match, "match");
    }

    /** Such as "Backend Developer at Acme Corp". */
    public static String nameOf(Job job) {
        return job.title().orElse("Untitled job") + job.company().map(company -> " at " + company).orElse("");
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

    /** The score to one decimal, "..." while it is being calculated, and empty for a job not analyzed (SRS-33). */
    public String score() {
        return job.analysisState() != AnalysisState.ANALYZED ? ""
                : match.map(known -> known.result().displayScore()).orElse("...");
    }

    /** Marks a job with required items I have no evidence for, whatever its score (SRS-32). */
    public String missing() {
        int count = match.map(known -> known.missingRequired().size()).orElse(0);
        return count == 0 ? "" : "Missing required: " + count;
    }

    /** The score, or empty when there is none to rank by. */
    OptionalDouble points() {
        return match.map(known -> known.result().score()).orElse(OptionalDouble.empty());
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
