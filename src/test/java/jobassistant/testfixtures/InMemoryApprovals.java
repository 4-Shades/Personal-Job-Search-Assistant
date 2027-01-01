package jobassistant.testfixtures;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import jobassistant.domain.application.Approval;
import jobassistant.domain.application.Approvals;
import jobassistant.domain.application.PackageId;

/** Approvals in memory. */
public final class InMemoryApprovals implements Approvals {

    private final Map<PackageId, Approval> approvals = new HashMap<>();

    @Override
    public synchronized void save(Approval approval) {
        approvals.put(approval.application(), approval);
    }

    @Override
    public synchronized Optional<Approval> find(PackageId application) {
        return Optional.ofNullable(approvals.get(application));
    }
}
