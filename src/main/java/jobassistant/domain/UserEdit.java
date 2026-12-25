package jobassistant.domain;

/**
 * Proof that a change comes from the user, required by every change that only the user may
 * make: entering or confirming evidence (SRS-10) and changing structured fields (SRS-12).
 *
 * <p>Only code in {@code jobassistant.ui}, in response to a user action, may call
 * {@link #fromUserAction()}, and no class may keep a token in a field. {@code ArchitectureTest}
 * enforces both, so an import, analysis, generation or scheduled run has no way to make these
 * changes. The approval token for submission (SRS-46) will follow the same pattern.
 */
public final class UserEdit {

    private UserEdit() {
    }

    /** Call only from the interface, while handling the user's action. */
    public static UserEdit fromUserAction() {
        return new UserEdit();
    }
}
