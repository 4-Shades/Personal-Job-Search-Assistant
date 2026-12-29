package jobassistant.app.analysis;

import jobassistant.domain.job.Job;

/** How the analysis of one job ended. */
public sealed interface AnalysisOutcome {

    /**
     * The requirements were saved.
     *
     * @param wholeDescription    false when the description was too long and only its beginning was read
     * @param instructionsLeftOut true when text addressed to an AI was left out (SRS-25)
     */
    record Analyzed(Job job, boolean wholeDescription, boolean instructionsLeftOut) implements AnalysisOutcome {
    }

    /** No valid output in {@link AnalyzeJob#MAX_ATTEMPTS} attempts: flagged, no requirements saved (SRS-23). */
    record NeedsReview(Job job) implements AnalysisOutcome {
    }

    /** The model could not be asked, so the job was not changed (SRS-3). The reason is for the user. */
    record LlmUnavailable(String reason) implements AnalysisOutcome {
    }

    /** The job no longer exists, for example because it was merged meanwhile. */
    record JobGone() implements AnalysisOutcome {
    }
}
