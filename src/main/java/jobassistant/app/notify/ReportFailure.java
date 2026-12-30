package jobassistant.app.notify;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import jobassistant.app.port.CredentialStore;
import jobassistant.app.port.MailSender;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.app.port.WorkflowRuns;
import jobassistant.domain.workflow.StartedBy;
import jobassistant.domain.workflow.WorkflowRun;

/**
 * Reports a failed run outside the window (SRS-6, SRS-64). The text names the workflow and the time,
 * not a job or the error: a notification can show on a locked screen, and an email leaves the computer.
 */
public final class ReportFailure {

    /** Enough to find the run before this one, also with other workflows in between. */
    private static final int LOOK_BACK = 200;

    private final Transactions transactions;
    private final WorkflowRuns runs;
    private final SettingsRepository settings;
    private final CredentialStore credentials;
    private final MailSender sender;
    private final ZoneId zone;

    public ReportFailure(Transactions transactions, WorkflowRuns runs, SettingsRepository settings,
            CredentialStore credentials, MailSender sender, ZoneId zone) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.runs = Objects.requireNonNull(runs, "runs");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.credentials = Objects.requireNonNull(credentials, "credentials");
        this.sender = Objects.requireNonNull(sender, "sender");
        this.zone = Objects.requireNonNull(zone, "zone");
    }

    /** False if this workflow failed the time before as well, so that a broken source is reported once. */
    public boolean isNews(WorkflowRun failed) {
        return failed.job().isPresent() || transactions.inTransaction(() -> runs.latest(LOOK_BACK)).stream()
                .filter(run -> run.workflow() == failed.workflow() && run.job().isEmpty() && run.endedAt().isPresent())
                .filter(run -> !run.id().equals(failed.id()) && !run.startedAt().isAfter(failed.startedAt()))
                .findFirst().map(before -> !before.hasFailed()).orElse(true);
    }

    public String title(WorkflowRun failed) {
        return failed.workflow().label() + " failed";
    }

    public String text(WorkflowRun failed) {
        return "The run of " + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT).withZone(zone)
                .format(failed.startedAt()) + " failed. The Automation tab of the application says why.";
    }

    /**
     * Emails the user if they switched that on, for scheduled runs: what they start themselves, they watch.
     *
     * @throws jobassistant.app.port.MailFailedException with a message for the user
     */
    public void email(WorkflowRun failed) {
        Optional<MailSettings> mail = transactions.inTransaction(settings::mail).filter(MailSettings::enabled);
        if (mail.isEmpty() || failed.startedBy() != StartedBy.SCHEDULE || !isNews(failed)) {
            return;
        }
        transactions.inTransaction(() -> credentials.get(ManageNotifications.PASSWORD))
                .ifPresent(password -> sender.send(mail.get(), password, title(failed), text(failed)));
    }
}
