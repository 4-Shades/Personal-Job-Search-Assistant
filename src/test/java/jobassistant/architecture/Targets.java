package jobassistant.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import jobassistant.app.port.SubmissionChannel;
import jobassistant.domain.UserApproval;
import jobassistant.domain.UserEdit;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.Approval;
import jobassistant.domain.application.Approvals;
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

    /** {@link Approvals#save}, on the store or any adapter: only the gate, which needs the user's token. */
    static final DescribedPredicate<JavaAccess<?>> SAVE_APPROVAL = DescribedPredicate.describe(
            "Approvals.save",
            access -> access.getTargetOwner().isAssignableTo(Approvals.class) && access.getName().equals("save"));

    /** The {@code restore} methods that rebuild stored items: only persistence may call them. */
    static final DescribedPredicate<JavaAccess<?>> RESTORE = DescribedPredicate.describe(
            "EvidenceItem, CandidateProfile, ApplicationPackage or Approval.restore",
            access -> (access.getTargetOwner().isEquivalentTo(EvidenceItem.class)
                    || access.getTargetOwner().isEquivalentTo(CandidateProfile.class)
                    || access.getTargetOwner().isEquivalentTo(ApplicationPackage.class)
                    || access.getTargetOwner().isEquivalentTo(Approval.class))
                    && access.getName().equals("restore"));

    private Targets() {
    }
}
