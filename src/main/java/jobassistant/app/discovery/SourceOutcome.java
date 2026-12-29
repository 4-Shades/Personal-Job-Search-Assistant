package jobassistant.app.discovery;

/** How reading one source ended in a discovery run. */
public enum SourceOutcome {
    /** Read; its listings went to intake. */
    FETCHED,
    /** Not marked as permitted, so no request was made (SRS-15). */
    SKIPPED_NOT_PERMITTED,
    /** Still waiting out a request to slow down, so no request was made (SRS-83). */
    PAUSED,
    /** The site asks for a login. Nothing was submitted (SRS-16). */
    LOGIN_REQUIRED,
    /** A CAPTCHA or other access check, or access refused. Not answered or retried (SRS-16). */
    BLOCKED,
    /** The site asked to slow down; the source is paused (SRS-83). */
    RATE_LIMITED,
    /** A page moved to another site, which was not followed (SRS-15). */
    REDIRECTED_ELSEWHERE,
    /** No reply, an error status, or a page that could not be read. */
    FAILED
}
