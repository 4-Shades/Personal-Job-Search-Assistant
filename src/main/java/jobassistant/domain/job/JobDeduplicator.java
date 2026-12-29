package jobassistant.domain.job;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Which listings are duplicates (SRS-18) and which may be (SRS-19). TDD.md test list 6.3.
 *
 * <ul>
 * <li>A <b>duplicate</b> has the same source and source identifier as a stored job, or the same
 * URL compared as in {@link JobUrls} (assumption A4). It is not stored. A listing merged away by
 * the user counts as a duplicate of the job it was merged into.</li>
 * <li>A <b>possible duplicate</b> has the same company, position and location as a stored job,
 * compared without case and with whitespace collapsed (assumption A5). It is stored and flagged
 * for review, never merged automatically. All three must be stated: an unknown value matches
 * nothing. A pair the user marked "Not a duplicate" is not flagged again.</li>
 * </ul>
 */
public final class JobDeduplicator {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /** The stored job this candidate duplicates, if any. Source identifier is checked first. */
    public Optional<Duplicate> findDuplicate(Job candidate, Collection<Job> stored,
            Collection<MergedIdentity> merged) {
        Objects.requireNonNull(candidate, "candidate");
        List<Job> others = stored.stream().filter(job -> !job.id().equals(candidate.id())).toList();
        Set<JobId> storedIds = others.stream().map(Job::id).collect(Collectors.toSet());
        List<MergedIdentity> live = merged.stream().filter(identity -> storedIds.contains(identity.keptJob())).toList();

        if (candidate.sourceJobId().isPresent()) {
            for (Job job : others) {
                if (job.source().equals(candidate.source()) && job.sourceJobId().equals(candidate.sourceJobId())) {
                    return Optional.of(new Duplicate(job.id(), Duplicate.Reason.SAME_SOURCE_ID));
                }
            }
            for (MergedIdentity identity : live) {
                if (identity.source().equals(candidate.source())
                        && identity.sourceJobId().equals(candidate.sourceJobId())) {
                    return Optional.of(new Duplicate(identity.keptJob(), Duplicate.Reason.SAME_SOURCE_ID));
                }
            }
        }
        Optional<String> url = candidate.normalizedUrl();
        if (url.isPresent()) {
            for (Job job : others) {
                if (job.normalizedUrl().equals(url)) {
                    return Optional.of(new Duplicate(job.id(), Duplicate.Reason.SAME_URL));
                }
            }
            for (MergedIdentity identity : live) {
                if (identity.normalizedUrl().equals(url)) {
                    return Optional.of(new Duplicate(identity.keptJob(), Duplicate.Reason.SAME_URL));
                }
            }
        }
        return Optional.empty();
    }

    /** The stored jobs this job may duplicate, in their stored order, leaving out dismissed pairs. */
    public List<Job> possibleDuplicatesOf(Job job, Collection<Job> stored, Set<JobPair> dismissed) {
        Objects.requireNonNull(job, "job");
        Optional<String> key = matchKey(job);
        if (key.isEmpty()) {
            return List.of();
        }
        return stored.stream()
                .filter(other -> !other.id().equals(job.id()))
                .filter(other -> matchKey(other).equals(key))
                .filter(other -> !dismissed.contains(JobPair.of(job.id(), other.id())))
                .toList();
    }

    /**
     * Every open flag among these jobs: each job against those found before it, oldest first.
     * Jobs found at the same instant are ordered by id, so the result does not depend on input order.
     */
    public List<DuplicateFlag> flags(Collection<Job> jobs, Set<JobPair> dismissed) {
        List<Job> ordered = new ArrayList<>(jobs);
        ordered.sort(Comparator.comparing(Job::discoveredAt).thenComparing(job -> job.id().value()));
        List<DuplicateFlag> flags = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            Job job = ordered.get(i);
            for (Job earlier : possibleDuplicatesOf(job, ordered.subList(0, i), dismissed)) {
                flags.add(new DuplicateFlag(job, earlier));
            }
        }
        return List.copyOf(flags);
    }

    /** Company, position and location compared without case and with whitespace collapsed (A5). */
    private static Optional<String> matchKey(Job job) {
        if (job.company().isEmpty() || job.title().isEmpty() || job.location().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(fold(job.company().get()) + "\n" + fold(job.title().get()) + "\n"
                + fold(job.location().get()));
    }

    private static String fold(String value) {
        return WHITESPACE.matcher(value.strip()).replaceAll(" ").toLowerCase(Locale.ROOT);
    }
}
