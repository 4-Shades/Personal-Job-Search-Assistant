package jobassistant.domain.document;

import java.time.Instant;
import java.util.Objects;
import jobassistant.domain.job.JobId;

/**
 * One saved version of a document with its job and, in its claims, its evidence links (SRS-44).
 * A version never changes: an edit is saved as the next one, so an approved version cannot be
 * overwritten.
 *
 * @param number counted from 1 for each job and kind of document
 */
public record DocumentVersion(DocumentVersionId id, JobId job, int number, DocumentBody body, Instant createdAt) {

    public DocumentVersion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(job, "job");
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(createdAt, "createdAt");
        if (number < 1) {
            throw new IllegalArgumentException("Versions are counted from 1, was " + number);
        }
    }

    public DocumentKind kind() {
        return body.kind();
    }

    /** Without the content, which is personal. */
    @Override
    public String toString() {
        return "DocumentVersion[" + id.value() + ", " + kind() + " " + number + "]";
    }
}
