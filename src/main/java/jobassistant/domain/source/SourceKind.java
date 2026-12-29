package jobassistant.domain.source;

/** How a source publishes its listings (SRS-4). */
public enum SourceKind {
    /** An RSS or Atom feed. */
    RSS,
    /** A career page that the site permits reading, with schema.org JobPosting data. */
    CAREER_PAGE
}
