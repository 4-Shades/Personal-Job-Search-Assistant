package jobassistant.testfixtures;

import jobassistant.domain.UserApproval;

/** Stands in for the interface in tests. Production code outside {@code ui} may not create a token. */
public final class UserApprovalFixture {

    private UserApprovalFixture() {
    }

    public static UserApproval token() {
        return UserApproval.fromUserAction();
    }
}
