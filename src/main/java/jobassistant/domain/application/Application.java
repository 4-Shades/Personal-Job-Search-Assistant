package jobassistant.domain.application;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * One application for a job: what it sends, and when it was sent (SRS-50). Once sent it no longer
 * changes, so it always shows the documents and values that were used.
 */
public record Application(ApplicationPackage content, Instant preparedAt, Optional<Instant> appliedAt) {

    public Application {
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(preparedAt, "preparedAt");
        Objects.requireNonNull(appliedAt, "appliedAt");
    }

    public PackageId id() {
        return content.id();
    }

    /** @param approval the approval of the content as it is now, if there is one */
    public ApplicationStatus status(Optional<Approval> approval) {
        if (appliedAt.isPresent()) {
            return ApplicationStatus.APPLIED;
        }
        return approval.isPresent() ? ApplicationStatus.READY : ApplicationStatus.PREPARING;
    }

    /** @throws IllegalStateException if it was sent already */
    public Application withContent(ApplicationPackage changed) {
        requireNotApplied();
        if (!changed.id().equals(id())) {
            throw new IllegalArgumentException("This is the content of another application");
        }
        return new Application(changed, preparedAt, appliedAt);
    }

    /** @throws IllegalStateException if it was sent already */
    public Application applied(Instant at) {
        requireNotApplied();
        return new Application(content, preparedAt, Optional.of(at));
    }

    private void requireNotApplied() {
        if (appliedAt.isPresent()) {
            throw new IllegalStateException("This application was sent already and can no longer change.");
        }
    }
}
