package jobassistant.domain.match;

import java.util.Objects;
import jobassistant.domain.evidence.EvidenceItem;

/**
 * How well a Verified project fits the job's role, for factor P. The limits come from comparing
 * synthetic roles and projects with the embedding model of decision 0002: a project for the role
 * scored 0.72 to 0.82, a project for another role mostly 0.44 to 0.62 (decision 0012).
 */
public record ProjectFit(EvidenceItem project, double similarity) {

    static final double NONE = 0.60;
    static final double FULL = 0.75;

    public ProjectFit {
        Objects.requireNonNull(project, "project");
        if (!project.isVerified()) {
            throw new IllegalArgumentException("Only Verified evidence counts (SRS-27)");
        }
    }

    /** From 0 (similarity up to {@value #NONE}) to 1 (from {@value #FULL}). */
    double relevance() {
        return Math.max(0, Math.min(1, (similarity - NONE) / (FULL - NONE)));
    }
}
