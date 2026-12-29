package jobassistant.architecture.violations;

import java.util.function.Supplier;
import jobassistant.app.port.SubmissionChannel;
import jobassistant.domain.UserApproval;
import jobassistant.domain.application.ApplicationPackage;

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
}
