package jobassistant.ui.jobs;

import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.job.JobRequirement;

/** One line of the match details; a line about a requirement can be selected to correct it (SRS-24). */
public record DetailLine(String text, Optional<JobRequirement> requirement) {

    public DetailLine {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(requirement, "requirement");
    }

    static DetailLine of(String text) {
        return new DetailLine(text, Optional.empty());
    }

    /** What the list shows. */
    @Override
    public String toString() {
        return text;
    }
}
