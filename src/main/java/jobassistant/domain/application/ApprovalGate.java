package jobassistant.domain.application;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.UserApproval;

/**
 * Holds the user's approvals (SRS-46). An approval counts only for the package it was given for,
 * unchanged since (SRS-47). Safe to use from several threads.
 */
public final class ApprovalGate {

    private final Clock clock;
    private final Approvals approvals;

    /** @param approvals where approvals are kept; only this class adds to it */
    public ApprovalGate(Approvals approvals, Clock clock) {
        this.approvals = Objects.requireNonNull(approvals, "approvals");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** The user approves the package as it is. An earlier approval of the package is replaced. */
    public synchronized Approval approve(ApplicationPackage application, UserApproval approval) {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(approval, "approval");
        Approval given = new Approval(application.id(), application.hash(), clock.instant());
        approvals.save(given);
        return given;
    }

    /** The approval of exactly this content, if there is one. */
    public synchronized Optional<Approval> approvalOf(ApplicationPackage application) {
        return approvals.find(application.id())
                .filter(approval -> approval.hash().equals(application.hash()));
    }

    public boolean isApproved(ApplicationPackage application) {
        return approvalOf(application).isPresent();
    }

    /** @throws NotApprovedException unless the user approved exactly this content */
    public Approval requireApproved(ApplicationPackage application) {
        return approvalOf(application).orElseThrow(NotApprovedException::new);
    }
}
