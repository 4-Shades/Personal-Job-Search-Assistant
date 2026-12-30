package jobassistant.headless;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import jobassistant.app.notify.ManageNotifications;
import jobassistant.app.notify.ReportFailure;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.Notifier;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.port.VaultSession;
import jobassistant.app.workflow.HeadlessRunner.Outcome;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.Workflow;
import jobassistant.domain.workflow.WorkflowRun;
import jobassistant.testfixtures.FakeDesktop;
import jobassistant.testfixtures.FakeVaults;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SRS-62")
@DisplayName("Headless command line")
class HeadlessAppTest {

    private final ByteArrayOutputStream printed = new ByteArrayOutputStream();

    private int report(Outcome outcome) {
        return HeadlessApp.report(outcome, new PrintStream(printed, true, StandardCharsets.UTF_8));
    }

    private static String read(String input) throws IOException {
        return new String(PassphraseInput.read(null, new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    @Tag("SRS-58")
    @DisplayName("the passphrase is the first line of the standard input, with any letters and spaces")
    void passphrase() throws IOException {
        assertThat(read("correct horse battery\r\nmore")).isEqualTo("correct horse battery");
        assertThat(read(" señor 日本 ")).isEqualTo(" señor 日本 ");
        assertThat(read("\uFEFFcorrect horse\n")).as("with the mark Windows PowerShell adds").isEqualTo("correct horse");
        assertThat(read("")).isEmpty();
        assertThat(read("\n")).isEmpty();
    }

    @Test
    @DisplayName("the exit code is 0 when the work is done or is done elsewhere, 1 for a failed run, 2 if it did not start")
    void exitCodes() {
        WorkflowRun run = WorkflowRun.start(Workflow.ANALYSIS, StartedBy.SCHEDULE, Optional.empty(), Instant.EPOCH);

        assertThat(report(new Outcome.Ran(List.of()))).isZero();
        assertThat(report(new Outcome.Ran(List.of(run.succeeded(Instant.EPOCH, "Fine"))))).isZero();
        assertThat(report(new Outcome.Skipped(SkipNotice.Reason.ALREADY_OPEN))).isZero();
        assertThat(report(new Outcome.Ran(List.of(run.failed(Instant.EPOCH, "Bad"))))).isEqualTo(1);
        assertThat(report(new Outcome.Skipped(SkipNotice.Reason.NOT_UNLOCKED))).isEqualTo(2);
        assertThat(report(new Outcome.NoVault())).isEqualTo(2);
        assertThat(report(new Outcome.UpgradeFailed(Path.of("backup")))).isEqualTo(2);
    }

    @Test
    @Tag("SRS-87")
    @DisplayName("what it prints names the workflow, not the job or the candidate")
    void printsNothingPersonal() {
        report(new Outcome.Ran(List.of(WorkflowRun.start(Workflow.DOCUMENTS, StartedBy.SCHEDULE, Optional.empty(),
                Instant.EPOCH).failed(Instant.EPOCH, "Java Developer at Acme Corp: no evidence"))));

        assertThat(printed.toString(StandardCharsets.UTF_8).strip())
                .isEqualTo("Resumes and cover letters: failed. See the run log in the application.");
    }

    @Test
    @Tag("SRS-6")
    @DisplayName("a failed run is emailed if the user wants that, and a mail server that refuses does not stop the run")
    void emails() {
        VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
        FakeDesktop mail = new FakeDesktop();
        new ManageNotifications(vault.transactions(), vault.settings(), vault.credentials(), mail).saveMail(
                new MailSettings(true, "smtp.example.com", 587, MailSettings.Security.STARTTLS, "alex@example.com",
                        "alex"), "secret");
        Notifier notifier = HeadlessApp.emailing(new ReportFailure(vault.transactions(), vault.workflowRuns(),
                vault.settings(), vault.credentials(), mail, ZoneOffset.UTC), new PrintStream(printed, true));
        WorkflowRun failed = WorkflowRun.start(Workflow.DISCOVERY, StartedBy.SCHEDULE, Optional.empty(), Instant.EPOCH)
                .failed(Instant.EPOCH, "Bad");

        notifier.runFailed(failed);
        assertThat(mail.mails).hasSize(1);
        mail.refuse = "smtp.example.com said no to alex";
        notifier.runFailed(failed);

        assertThat(printed.toString().strip()).isEqualTo("The email about a failed run was not sent.");
    }
}
