package jobassistant.app.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Optional;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.MailSettings.Security;
import jobassistant.app.workflow.WorkflowsFixture;
import jobassistant.domain.job.JobId;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;
import jobassistant.testfixtures.FakeDesktop;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 10, the email scenario, for failed runs; reminders follow in phase 26. */
@Tag("usecase")
@Tag("SRS-6")
@DisplayName("Notifications outside the window")
class ReportFailureTest {

    private static final MailSettings MAIL = new MailSettings(true, "smtp.example.com", 587, Security.STARTTLS,
            "alex@example.com", "alex");

    private final WorkflowsFixture app = new WorkflowsFixture();
    private final FakeDesktop desktop = new FakeDesktop();
    private final ManageNotifications manage = new ManageNotifications(app.vault.transactions(), app.vault.settings(),
            app.vault.credentials(), desktop);
    private final ReportFailure report = new ReportFailure(app.vault.transactions(), app.vault.workflowRuns(),
            app.vault.settings(), app.vault.credentials(), desktop, ZoneOffset.UTC);

    private static MailSettings with(boolean enabled, String server, String username) {
        return new MailSettings(enabled, server, 587, Security.STARTTLS, "alex@example.com", username);
    }

    private WorkflowRun failed(StartedBy startedBy, Optional<JobId> job) {
        app.clock.advance(Duration.ofMinutes(5));
        WorkflowRun run = WorkflowRun.start(Workflow.DISCOVERY, startedBy, job, app.clock.instant())
                .failed(app.clock.instant(), "Java Developer at Acme Corp: status 500");
        app.vault.workflowRuns().save(run);
        return run;
    }

    private void succeeded() {
        app.clock.advance(Duration.ofMinutes(5));
        app.vault.workflowRuns().save(WorkflowRun.start(Workflow.DISCOVERY, StartedBy.SCHEDULE, Optional.empty(),
                app.clock.instant()).succeeded(app.clock.instant(), "Fine"));
    }

    @Nested
    @Tag("SRS-64")
    @DisplayName("A failed run")
    class Failed {

        @Test
        @DisplayName("Scenario: while email is disabled, no email is sent")
        void disabled() {
            report.email(failed(StartedBy.SCHEDULE, Optional.empty()));
            manage.saveMail(with(false, "smtp.example.com", "alex"), "secret");
            succeeded();
            report.email(failed(StartedBy.SCHEDULE, Optional.empty()));

            assertThat(desktop.mails).isEmpty();
        }

        @Test
        @Tag("SRS-86")
        @DisplayName("is emailed with the workflow and the time, and nothing about jobs")
        void emailed() {
            manage.saveMail(MAIL, "secret");

            report.email(failed(StartedBy.SCHEDULE, Optional.empty()));

            assertThat(desktop.mails).containsExactly(new FakeDesktop.Mail(MAIL, "secret", "Job discovery failed",
                    "The run of 2027-01-05 06:05 failed. The Automation tab of the application says why."));
        }

        @Test
        @DisplayName("is emailed only if it was scheduled: what the user starts, they watch")
        void scheduledOnly() {
            manage.saveMail(MAIL, "secret");

            report.email(failed(StartedBy.USER, Optional.empty()));
            report.email(failed(StartedBy.USER, Optional.of(JobId.random())));

            assertThat(desktop.mails).isEmpty();
        }

        @Test
        @DisplayName("that keeps failing is news once, until a run succeeds")
        void onceUntilItWorks() {
            assertThat(report.isNews(failed(StartedBy.SCHEDULE, Optional.empty()))).isTrue();
            assertThat(report.isNews(failed(StartedBy.USER, Optional.of(JobId.random())))).as("one job").isTrue();
            assertThat(report.isNews(failed(StartedBy.SCHEDULE, Optional.empty()))).isFalse();
            succeeded();
            assertThat(report.isNews(failed(StartedBy.SCHEDULE, Optional.empty()))).isTrue();
        }
    }

    @Nested
    @Tag("SRS-85")
    @DisplayName("The email settings")
    class Settings {

        @Test
        @DisplayName("keep the password among the credentials, and keep it if none is typed")
        void password() {
            manage.saveMail(MAIL, "secret");
            manage.saveMail(with(true, "SMTP.example.com", "alex"), "");

            assertThat(app.vault.credentials().get(ManageNotifications.PASSWORD)).hasValue("secret");
            assertThat(manage.mail()).hasValue(with(true, "SMTP.example.com", "alex"));
        }

        @Test
        @DisplayName("never give a saved password to another server or user")
        void otherServer() {
            manage.saveMail(MAIL, "secret");

            assertThatThrownBy(() -> manage.saveMail(with(true, "smtp.example.net", "alex"), ""))
                    .hasMessage("Enter the password for this mail server and user name");
            assertThatThrownBy(() -> manage.saveMail(with(true, "smtp.example.com", "sam"), ""))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(manage.mail()).hasValue(MAIL);
        }

        @Test
        @DisplayName("without the password, email is off")
        void removed() {
            manage.saveMail(MAIL, "secret");
            manage.removePassword();

            report.email(failed(StartedBy.SCHEDULE, Optional.empty()));

            assertThat(manage.hasPassword()).isFalse();
            assertThat(manage.mail()).hasValue(with(false, "smtp.example.com", "alex"));
            assertThat(desktop.mails).isEmpty();
        }

        @Test
        @DisplayName("refuse addresses and servers that could add lines or recipients to an email")
        void checked() {
            for (String address : new String[] {"alex", "a@b.c, x@y.z", "a@b.c\r\nBcc: x@y.z", "<a@b.c>", ""}) {
                assertThatThrownBy(() -> new MailSettings(true, "smtp.example.com", 587, Security.TLS, address, "u"))
                        .as(address).isInstanceOf(IllegalArgumentException.class);
            }
            assertThatThrownBy(() -> with(true, "smtp example", "u")).hasMessageContaining("mail server's name");
            assertThatThrownBy(() -> with(true, "smtp.example.com", "a\nb")).hasMessageContaining("user name");
            assertThatThrownBy(() -> new MailSettings(true, "smtp.example.com", 0, Security.TLS, "a@b.c", "u"))
                    .hasMessageContaining("port");
        }
    }
}
