package jobassistant.domain.job;

/** Where a job is in requirement extraction (SRS-21, SRS-23). */
public enum AnalysisState {
    NOT_ANALYZED,
    ANALYZED,
    /** Extraction gave no valid output after three attempts (A3). */
    NEEDS_REVIEW
}
