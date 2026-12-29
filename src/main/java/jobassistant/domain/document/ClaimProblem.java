package jobassistant.domain.document;

import java.util.Objects;

/** Why a claim is not supported, in words for the user. */
public record ClaimProblem(Kind kind, String message) {

    /** What kind of statement lacks support. */
    public enum Kind {
        NO_EVIDENCE,
        EVIDENCE_GONE,
        UNCONFIRMED_EVIDENCE,
        YEARS,
        CERTIFICATION,
        EDUCATION,
        EMPLOYER,
        TITLE,
        DATE,
        NUMBER,
        NAME,
        /** Leading, awards, results or a level of skill. */
        UNSUPPORTED,
        /** Most of the claim's words are not in the evidence. */
        WORDING
    }

    public ClaimProblem {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(message, "message");
    }
}
