package jobassistant.app.application;

import static jobassistant.testfixtures.PackageBuilder.aPackage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import jobassistant.app.port.SubmissionChannel;
import jobassistant.app.port.SubmissionLog;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.ApprovalGate;
import jobassistant.domain.application.NotApprovedException;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.SubmissionAttempt.State;
import jobassistant.domain.application.SubmissionAttempt;
import jobassistant.testfixtures.InMemoryApprovals;
import jobassistant.testfixtures.InMemorySubmissionLog;
import jobassistant.testfixtures.RecordingSubmissionChannel;
import jobassistant.testfixtures.UserApprovalFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 9: nothing is sent without approval, and nothing is sent twice. */
@Tag("unit")
@Tag("SRS-46")
@Tag("SRS-92")
@Tag("V4")
@DisplayName("Submit an application")
class SubmitApplicationTest {

    private final Clock clock = Clock.fixed(Instant.parse("2027-01-15T08:00:00Z"), ZoneOffset.UTC);
    private final ApprovalGate gate = new ApprovalGate(new InMemoryApprovals(), clock);
    private final RecordingSubmissionChannel channel = new RecordingSubmissionChannel();
    private final InMemorySubmissionLog log = new InMemorySubmissionLog();
    private final SubmitApplication submit = new SubmitApplication(gate, channel, log, clock);
    private final ApplicationPackage prepared = aPackage().field("expectedSalary", "40000").build();

    private List<State> logged() {
        return log.of(prepared.id()).stream().map(SubmissionAttempt::state).toList();
    }

    private void approve(ApplicationPackage application) {
        gate.approve(application, UserApprovalFixture.token());
    }

    @Test
    @DisplayName("Scenario: an unapproved package is not sent, and the request is recorded as refused")
    void unapproved() {
        assertThatThrownBy(() -> submit.submit(prepared)).isInstanceOf(NotApprovedException.class);

        assertThat(channel.sent()).isEmpty();
        assertThat(logged()).containsExactly(State.REFUSED);
    }

    @Test
    @Tag("SRS-47")
    @DisplayName("Scenario: a package edited after approval is not sent until it is approved again")
    void editedAfterApproval() {
        approve(prepared);
        ApplicationPackage edited = prepared.withField("expectedSalary", "45000");
        assertThatThrownBy(() -> submit.submit(edited)).isInstanceOf(NotApprovedException.class);
        assertThat(channel.sent()).isEmpty();

        approve(edited);

        assertThat(submit.submit(edited)).isInstanceOf(SubmissionChannel.Result.Sent.class);
        assertThat(channel.sent()).containsExactly(edited);
        assertThat(logged()).containsExactly(State.REFUSED, State.STARTED, State.SENT);
    }

    @Test
    @Tag("SRS-65")
    @DisplayName("a package that was sent is not sent again, also after another approval")
    void notTwice() {
        approve(prepared);
        submit.submit(prepared);
        ApplicationPackage edited = prepared.withField("expectedSalary", "45000");
        approve(edited);

        assertThatThrownBy(() -> submit.submit(edited)).isInstanceOf(AlreadySubmittedException.class)
                .hasMessage("This application was already submitted.");

        assertThat(channel.sent()).hasSize(1);
    }

    @Test
    @Tag("SRS-65")
    @DisplayName("an unknown outcome is not retried automatically (A10)")
    void unknownOutcome() {
        approve(prepared);
        channel.failWith(new IllegalStateException("connection reset"));

        assertThat(submit.submit(prepared)).isInstanceOf(SubmissionChannel.Result.Unknown.class);
        assertThatThrownBy(() -> submit.submit(prepared)).isInstanceOf(AlreadySubmittedException.class)
                .hasMessageContaining("may have been submitted");

        assertThat(channel.sent()).hasSize(1);
        assertThat(logged()).startsWith(State.STARTED, State.UNKNOWN);
    }

    @Test
    @Tag("SRS-65")
    @DisplayName("a crash while sending counts as unknown: the start is recorded before anything is sent")
    void crashWhileSending() {
        approve(prepared);
        log.record(new SubmissionAttempt(prepared.id(), prepared.hash(), clock.instant(), State.STARTED));

        assertThatThrownBy(() -> submit.submit(prepared)).isInstanceOf(AlreadySubmittedException.class);

        assertThat(channel.sent()).isEmpty();
    }

    @Test
    @DisplayName("a package that certainly was not sent can be tried again")
    void notSent() {
        approve(prepared);
        channel.answer(new SubmissionChannel.Result.NotSent("The portal is closed for maintenance"));
        submit.submit(prepared);
        channel.answer(new SubmissionChannel.Result.Sent());

        assertThat(submit.submit(prepared)).isInstanceOf(SubmissionChannel.Result.Sent.class);

        assertThat(channel.sent()).hasSize(2);
    }

    @Test
    @DisplayName("nothing is sent when the start cannot be recorded")
    void logFails() {
        approve(prepared);
        SubmissionLog broken = new SubmissionLog() {
            @Override
            public void record(SubmissionAttempt attempt) {
                throw new IllegalStateException("disk full");
            }

            @Override
            public List<SubmissionAttempt> of(PackageId application) {
                return List.of();
            }
        };

        assertThatThrownBy(() -> new SubmitApplication(gate, channel, broken, clock).submit(prepared))
                .hasMessage("disk full");

        assertThat(channel.sent()).isEmpty();
    }
}
