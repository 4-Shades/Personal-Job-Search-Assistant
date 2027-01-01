package jobassistant.domain.application;

import java.util.Optional;

/** Where {@link ApprovalGate} keeps the user's approvals, at most one for each package (SRS-46). */
public interface Approvals {

    /** Replaces an earlier approval of the same package. Only {@link ApprovalGate} may call it. */
    void save(Approval approval);

    Optional<Approval> find(PackageId application);
}
