package jobassistant.app.application;

import java.time.Clock;
import java.util.Objects;
import jobassistant.app.port.SubmissionChannel;
import jobassistant.app.port.SubmissionChannel.Result;
import jobassistant.app.port.SubmissionLog;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.ApprovalGate;
import jobassistant.domain.application.NotApprovedException;
import jobassistant.domain.application.SubmissionAttempt;
import jobassistant.domain.application.SubmissionAttempt.State;

/**
 * The only way to send an application. It sends nothing the user did not approve as it is
 * (SRS-46, SRS-47), and nothing that was sent before or may have been (SRS-65, assumption A10).
 */
public final class SubmitApplication {

    private final ApprovalGate gate;
    private final SubmissionChannel channel;
    private final SubmissionLog log;
    private final Clock clock;

    public SubmitApplication(ApprovalGate gate, SubmissionChannel channel, SubmissionLog log, Clock clock) {
        this.gate = Objects.requireNonNull(gate, "gate");
        this.channel = Objects.requireNonNull(channel, "channel");
        this.log = Objects.requireNonNull(log, "log");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * @throws NotApprovedException      if this content is not approved; the request is recorded as refused
     * @throws AlreadySubmittedException if the package was sent, or may have been
     */
    public synchronized Result submit(ApplicationPackage application) {
        try {
            gate.requireApproved(application);
        } catch (NotApprovedException e) {
            record(application, State.REFUSED);
            throw e;
        }
        log.of(application.id()).stream().map(SubmissionAttempt::state).filter(state -> state != State.REFUSED)
                .reduce((earlier, later) -> later).filter(last -> last != State.NOT_SENT).ifPresent(last -> {
                    throw new AlreadySubmittedException(last == State.SENT);
                });
        // Recorded first: after a crash while sending, the start alone shows that it may have been sent.
        record(application, State.STARTED);
        Result result = send(application);
        record(application, switch (result) {
            case Result.Sent sent -> State.SENT;
            case Result.NotSent notSent -> State.NOT_SENT;
            case Result.Unknown unknown -> State.UNKNOWN;
        });
        return result;
    }

    private Result send(ApplicationPackage application) {
        try {
            return Objects.requireNonNullElseGet(channel.submit(application), Result.Unknown::new);
        } catch (RuntimeException e) {
            return new Result.Unknown();
        }
    }

    private void record(ApplicationPackage application, State state) {
        log.record(new SubmissionAttempt(application.id(), application.hash(), clock.instant(), state));
    }
}
