package jobassistant.app.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import jobassistant.app.port.PageNotOpenedException;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.ApplicationStatus;
import jobassistant.domain.application.NotApprovedException;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.PackagedDocument;
import jobassistant.domain.application.SubmissionAttempt.State;
import jobassistant.testfixtures.ApplicationsFixture;
import jobassistant.testfixtures.RecordingSubmissionChannel;
import jobassistant.testfixtures.UserApprovalFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 9: the user applies on the employer's page. */
@Tag("unit")
@Tag("SRS-48")
@Tag("SRS-50")
@DisplayName("Apply manually")
class ApplyManuallyTest {

    private final ApplicationsFixture given = new ApplicationsFixture();
    private final ApplicationEntry entry = given.manage.prepare(given.backend.id()).entry();
    private final PackageId id = entry.application().id();

    @Test
    @Tag("SRS-46")
    @Tag("V4")
    @DisplayName("Scenario: an unapproved package is neither opened nor marked, and each request is recorded as refused")
    void unapproved() {
        assertThatThrownBy(() -> given.apply.openPage(id)).isInstanceOf(NotApprovedException.class);
        assertThatThrownBy(() -> given.apply.markApplied(id)).isInstanceOf(NotApprovedException.class);

        assertThat(given.desktop.pages).isEmpty();
        assertThat(given.stored(id).application().appliedAt()).isEmpty();
        assertThat(given.logged(id)).containsExactly(State.REFUSED, State.REFUSED);
    }

    @Test
    @Tag("SRS-47")
    @Tag("V4")
    @DisplayName("Scenario: a package edited after approval is refused until it is approved again")
    void edited() {
        given.approved(entry);
        given.manage.setField(id, "Expected salary", "40000");
        assertThatThrownBy(() -> given.apply.markApplied(id)).isInstanceOf(NotApprovedException.class);

        given.approved(given.stored(id));
        given.apply.markApplied(id);

        assertThat(given.logged(id)).containsExactly(State.REFUSED, State.SENT);
    }

    @Test
    @Tag("SRS-86")
    @DisplayName("Scenario: the page opens with the job's address only, as often as needed")
    void opens() {
        given.approved(entry);

        given.apply.openPage(id);
        assertThat(given.apply.openPage(id)).isEqualTo(URI.create("https://jobs.example.com/apply/1"));

        assertThat(given.desktop.pages).hasSize(2).containsOnly(URI.create("https://jobs.example.com/apply/1"));
        assertThat(given.logged(id)).as("opening a page sends nothing").isEmpty();
    }

    @Test
    @DisplayName("a browser that does not start leaves the application approved")
    void noBrowser() {
        given.approved(entry);
        given.desktop.refuse = "No browser";

        assertThatThrownBy(() -> given.apply.openPage(id)).isInstanceOf(PageNotOpenedException.class);
        assertThat(given.stored(id).status()).isEqualTo(ApplicationStatus.READY);
    }

    @Test
    @DisplayName("Scenario: marking it applied records the status, the time and the document versions")
    void applied() {
        given.approved(entry);
        given.clock.advance(Duration.ofHours(2));

        given.apply.markApplied(id);

        ApplicationEntry stored = given.stored(id);
        assertThat(stored.status()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(stored.application().appliedAt()).hasValue(ApplicationsFixture.NOW.plus(Duration.ofHours(2)));
        assertThat(stored.application().content().documents()).extracting(PackagedDocument::version)
                .containsExactly(given.resume.id(), given.letter.id());
        assertThat(given.logged(id)).containsExactly(State.SENT);
    }

    @Test
    @Tag("SRS-65")
    @DisplayName("once applied, it is not changed, approved or sent again, by hand or through a channel")
    void onlyOnce() {
        given.approved(entry);
        Application applied = given.apply.markApplied(id);
        RecordingSubmissionChannel channel = new RecordingSubmissionChannel();
        SubmitApplication submit = new SubmitApplication(given.gate, channel, given.vault.submissionLog(), given.clock);

        assertThatThrownBy(() -> given.apply.markApplied(id)).isInstanceOf(AlreadySubmittedException.class);
        assertThatThrownBy(() -> given.apply.openPage(id)).isInstanceOf(AlreadySubmittedException.class);
        assertThatThrownBy(() -> submit.submit(applied.content())).isInstanceOf(AlreadySubmittedException.class);
        assertThatThrownBy(() -> given.manage.setField(id, "Location", "Cebu"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> given.manage.approve(applied.content(), UserApprovalFixture.token(), List.of()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(channel.sent()).isEmpty();
        assertThat(given.logged(id)).containsExactly(State.SENT);
    }
}
