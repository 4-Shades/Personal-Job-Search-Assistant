package jobassistant.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import jobassistant.domain.UserEdit;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.CandidateProfile;

/** Methods whose callers are restricted. Each matches calls and method references. */
final class Targets {

    /** {@link UserEdit#fromUserAction()}: only the interface may call it. */
    static final DescribedPredicate<JavaAccess<?>> USER_EDIT_FACTORY = DescribedPredicate.describe(
            "UserEdit.fromUserAction()",
            access -> access.getTargetOwner().isEquivalentTo(UserEdit.class)
                    && access.getName().equals("fromUserAction"));

    /** The {@code restore} methods that rebuild stored items: only persistence may call them. */
    static final DescribedPredicate<JavaAccess<?>> RESTORE = DescribedPredicate.describe(
            "EvidenceItem.restore or CandidateProfile.restore",
            access -> (access.getTargetOwner().isEquivalentTo(EvidenceItem.class)
                    || access.getTargetOwner().isEquivalentTo(CandidateProfile.class))
                    && access.getName().equals("restore"));

    private Targets() {
    }
}
