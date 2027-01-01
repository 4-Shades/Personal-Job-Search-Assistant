package jobassistant.app.application;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Function;
import jobassistant.app.port.Applications;
import jobassistant.app.port.PageOpener;
import jobassistant.app.port.SubmissionLog;
import jobassistant.app.port.Transactions;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.ApprovalGate;
import jobassistant.domain.application.NotApprovedException;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.SubmissionAttempt;
import jobassistant.domain.application.SubmissionAttempt.State;

/**
 * The user sends an approved application on the employer's own page and says so afterwards
 * (SRS-48, SRS-50). The application itself sends nothing.
 */
public final class ApplyManually {

    private final Transactions transactions;
    private final Applications applications;
    private final ApprovalGate gate;
    private final SubmissionLog log;
    private final PageOpener pages;
    private final Clock clock;

    public ApplyManually(Transactions transactions, Applications applications, ApprovalGate gate, SubmissionLog log,
            PageOpener pages, Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.applications = Objects.requireNonNull(applications, "applications");
        this.gate = Objects.requireNonNull(gate, "gate");
        this.log = Objects.requireNonNull(log, "log");
        this.pages = Objects.requireNonNull(pages, "pages");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Opens the job's page in the browser, with nothing of the candidate in the address.
     *
     * @return the page
     * @throws NotApprovedException if this content is not approved; the request is recorded as refused
     * @throws AlreadySubmittedException if it was sent already
     * @throws jobassistant.app.port.PageNotOpenedException if the browser could not be started
     */
    public URI openPage(PackageId id) {
        URI page = ifApproved(id, application -> application.content().destination()
                .orElseThrow(() -> new IllegalStateException("The job states no page to apply on.")));
        pages.open(page);
        return page;
    }

    /**
     * Records that the user sent the application, with the time. Its documents and values are kept as
     * they are now.
     *
     * @throws NotApprovedException if this content is not approved; the request is recorded as refused
     * @throws AlreadySubmittedException if it was sent already
     */
    public Application markApplied(PackageId id) {
        return ifApproved(id, application -> {
            Instant now = clock.instant();
            Application applied = application.applied(now);
            applications.save(applied);
            log.record(new SubmissionAttempt(id, application.content().hash(), now, State.SENT));
            return applied;
        });
    }

    private <T> T ifApproved(PackageId id, Function<Application, T> action) {
        try {
            return transactions.inTransaction(() -> {
                Application application = find(id);
                if (application.appliedAt().isPresent()) {
                    throw new AlreadySubmittedException(true);
                }
                gate.requireApproved(application.content());
                return action.apply(application);
            });
        } catch (NotApprovedException e) {
            // In a transaction of its own: the refused one is rolled back.
            transactions.run(() -> log.record(new SubmissionAttempt(id, find(id).content().hash(), clock.instant(),
                    State.REFUSED)));
            throw e;
        }
    }

    private Application find(PackageId id) {
        return applications.find(id).orElseThrow(() -> new IllegalStateException("That application no longer exists."));
    }
}
