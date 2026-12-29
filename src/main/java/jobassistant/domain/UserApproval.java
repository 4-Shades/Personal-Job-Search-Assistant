package jobassistant.domain;

/**
 * Proof that the user approved an application package, required by
 * {@link jobassistant.domain.application.ApprovalGate} (SRS-46).
 *
 * <p>Like {@link UserEdit}, only code in {@code jobassistant.ui} may create one, while handling the
 * user's approval, and no class may keep one. {@code ArchitectureTest} enforces both, so a
 * scheduled or headless run has no way to approve.
 */
public final class UserApproval {

    private UserApproval() {
    }

    /** Call only from the interface, while handling the user's approval. */
    public static UserApproval fromUserAction() {
        return new UserApproval();
    }
}
