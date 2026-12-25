package jobassistant.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import jobassistant.domain.UserEdit;

/** Matches calls and method references to {@link UserEdit#fromUserAction()}. */
final class UserEditFactory {

    static final DescribedPredicate<JavaAccess<?>> TARGET = DescribedPredicate.describe(
            "UserEdit.fromUserAction()",
            access -> access.getTargetOwner().isEquivalentTo(UserEdit.class)
                    && access.getName().equals("fromUserAction"));

    private UserEditFactory() {
    }
}
