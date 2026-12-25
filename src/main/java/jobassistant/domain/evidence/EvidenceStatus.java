package jobassistant.domain.evidence;

/** SRS-9. Only Verified evidence counts toward the score (SRS-27) and supports claims (SRS-36). */
public enum EvidenceStatus {
    /** Entered or confirmed by the user. */
    VERIFIED,
    /** Derived from a document or repository and not yet confirmed (SRS-10). */
    INFERRED
}
