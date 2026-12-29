package jobassistant.domain.application;

import java.time.Instant;
import java.util.Objects;

/** The user's approval of one package as it was at that moment. Only {@link ApprovalGate} creates one. */
public final class Approval {

    private final PackageId application;
    private final PackageHash hash;
    private final Instant approvedAt;

    Approval(PackageId application, PackageHash hash, Instant approvedAt) {
        this.application = Objects.requireNonNull(application, "application");
        this.hash = Objects.requireNonNull(hash, "hash");
        this.approvedAt = Objects.requireNonNull(approvedAt, "approvedAt");
    }

    public PackageId application() {
        return application;
    }

    /** The package's content when it was approved. */
    public PackageHash hash() {
        return hash;
    }

    public Instant approvedAt() {
        return approvedAt;
    }
}
