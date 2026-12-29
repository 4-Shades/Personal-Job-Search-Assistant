package jobassistant.domain.profile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.Collections;
import jobassistant.domain.job.WorkArrangement;

/**
 * The roles, locations and work arrangements the candidate is looking for (SRS-30). Entries are
 * trimmed, blank ones dropped and repeats (ignoring case) kept once, in the order given.
 */
public record JobTargets(List<String> roles, List<String> locations, Set<WorkArrangement> arrangements) {

    /** The longest role or location the vault stores. */
    public static final int MAX_LENGTH = 200;

    private static final JobTargets NONE = new JobTargets(List.of(), List.of(), Set.of());

    public JobTargets {
        roles = clean(roles, "role");
        locations = clean(locations, "location");
        Objects.requireNonNull(arrangements, "arrangements");
        if (arrangements.contains(WorkArrangement.NOT_STATED)) {
            throw new IllegalArgumentException("\"Not stated\" cannot be a target work arrangement");
        }
        EnumSet<WorkArrangement> ordered = EnumSet.noneOf(WorkArrangement.class);
        ordered.addAll(arrangements);
        arrangements = Collections.unmodifiableSet(ordered);
    }

    public static JobTargets none() {
        return NONE;
    }

    private static List<String> clean(Collection<String> entries, String what) {
        Objects.requireNonNull(entries, what + "s");
        List<String> kept = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String entry : entries) {
            String stripped = Objects.requireNonNull(entry, what).strip();
            if (stripped.isEmpty()) {
                continue;
            }
            if (stripped.length() > MAX_LENGTH) {
                throw new IllegalArgumentException(
                        "A target " + what + " must have at most " + MAX_LENGTH + " characters");
            }
            if (seen.add(stripped.toLowerCase(Locale.ROOT))) {
                kept.add(stripped);
            }
        }
        return List.copyOf(kept);
    }
}
