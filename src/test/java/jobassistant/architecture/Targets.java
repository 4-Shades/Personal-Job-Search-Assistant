package jobassistant.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import jobassistant.app.port.SubmissionChannel;
import jobassistant.domain.UserApproval;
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

    /** {@link UserApproval#fromUserAction()}: only the interface may call it. */
    static final DescribedPredicate<JavaAccess<?>> USER_APPROVAL_FACTORY = DescribedPredicate.describe(
            "UserApproval.fromUserAction()",
            access -> access.getTargetOwner().isEquivalentTo(UserApproval.class)
                    && access.getName().equals("fromUserAction"));

    /** {@link SubmissionChannel#submit}, on the port or any adapter: only the use case behind the gate. */
    static final DescribedPredicate<JavaAccess<?>> SUBMIT = DescribedPredicate.describe(
            "SubmissionChannel.submit",
            access -> access.getTargetOwner().isAssignableTo(SubmissionChannel.class)
                    && access.getName().equals("submit"));

    /** The {@code restore} methods that rebuild stored items: only persistence may call them. */
    static final DescribedPredicate<JavaAccess<?>> RESTORE = DescribedPredicate.describe(
            "EvidenceItem.restore or CandidateProfile.restore",
            access -> (access.getTargetOwner().isEquivalentTo(EvidenceItem.class)
                    || access.getTargetOwner().isEquivalentTo(CandidateProfile.class))
                    && access.getName().equals("restore"));

    private Targets() {
    }
}
