package jobassistant.architecture.violations;

import java.time.Instant;
import java.util.function.Supplier;
import jobassistant.app.application.ApplyManually;
import jobassistant.app.port.SubmissionChannel;
import jobassistant.domain.UserApproval;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.Approval;
import jobassistant.domain.application.Approvals;
import jobassistant.domain.application.PackageId;

/** Breaks the approval rules on purpose, so {@code ArchitectureTest} can prove they bite. */
public final class SchedulerThatForgesApprovals {

    private UserApproval kept;

    public UserApproval forge() {
        kept = UserApproval.fromUserAction();
        return kept;
    }

    public Supplier<UserApproval> forgeLater() {
        return UserApproval::fromUserAction;
    }

    public void sendPastTheGate(SubmissionChannel channel, ApplicationPackage application) {
        channel.submit(application);
    }

    public void storePastTheGate(Approvals approvals, ApplicationPackage application) {
        approvals.save(Approval.restore(application.id(), application.hash(), Instant.EPOCH));
    }

    public void useTheUseCase(ApplyManually apply, PackageId application) {
        apply.markApplied(application);
    }
}
