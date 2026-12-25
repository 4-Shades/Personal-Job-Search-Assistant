package jobassistant.testfixtures;

import jobassistant.domain.UserEdit;

/**
 * Stands in for the interface in tests. Production code outside {@code ui} may not create a
 * {@link UserEdit}; {@code ArchitectureTest} enforces that.
 */
public final class UserEditFixture {

    private UserEditFixture() {
    }

    public static UserEdit token() {
        return UserEdit.fromUserAction();
    }
}
