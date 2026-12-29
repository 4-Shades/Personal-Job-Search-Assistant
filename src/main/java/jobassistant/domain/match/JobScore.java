package jobassistant.domain.match;

import java.util.List;
import java.util.Objects;
import jobassistant.domain.job.Job;

/** A job's score with everything that explains it: evidence per requirement, factors and weights (SRS-31, SRS-69). */
public record JobScore(Job job, List<RequirementMatch> matches, FactorBreakdown breakdown, MatchResult result) {

    public JobScore {
        Objects.requireNonNull(job, "job");
        matches = List.copyOf(matches);
        Objects.requireNonNull(breakdown, "breakdown");
        Objects.requireNonNull(result, "result");
    }

    /** Required items without evidence, shown first whatever the score (SRS-32). */
    public List<RequirementMatch> missingRequired() {
        return matches.stream().filter(RequirementMatch::missingRequired).toList();
    }
}
