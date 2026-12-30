package jobassistant.headless;

import java.io.IOException;
import java.io.PrintStream;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import jobassistant.app.notify.ReportFailure;
import jobassistant.app.port.Notifier;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.port.VaultSession;
import jobassistant.app.workflow.HeadlessRunner.Outcome;
import jobassistant.app.workflow.HeadlessRunner;
import jobassistant.domain.workflow.WorkflowRun;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.mail.SmtpMailSender;
import jobassistant.infra.vault.FileSkipNotices;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.infra.vault.VaultSettings;
import jobassistant.wiring.AnalysisAdapters;
import jobassistant.wiring.DiscoveryAdapters;
import jobassistant.wiring.MatchingAdapters;
import jobassistant.wiring.WorkflowServices;

/**
 * The application started with {@value #FLAG} (SRS-62). What it prints holds nothing personal (SRS-87):
 * the results are in the run log, and the interface reports failed and skipped runs.
 */
public final class HeadlessApp {

    public static final String FLAG = "--headless";

    /** Everything due was done, nothing was due, or the application was open and does the work itself. */
    static final int OK = 0;
    /** A run failed; it is in the run log. */
    static final int RUN_FAILED = 1;
    /** The vault could not be opened. */
    static final int NOT_STARTED = 2;

    private HeadlessApp() {
    }

    /** @return the exit code */
    public static int run() {
        char[] passphrase = {};
        try {
            passphrase = PassphraseInput.read(System.console(), System.in);
            Clock clock = Clock.systemDefaultZone();
            return report(new HeadlessRunner(new H2Vaults(VaultSettings.defaults()),
                    PropertiesAppConfigStore.forCurrentUser(), new FileSkipNotices(),
                    session -> runDue(session, clock), clock).run(passphrase), System.out);
        } catch (IOException | RuntimeException e) {
            // Only the kind: a message could quote what was being worked on.
            System.out.println("The run could not be finished: " + e.getClass().getSimpleName());
            return NOT_STARTED;
        } finally {
            Arrays.fill(passphrase, '\0');
        }
    }

    private static List<WorkflowRun> runDue(VaultSession session, Clock clock) {
        WorkflowServices services = WorkflowServices.over(session,
                emailing(new ReportFailure(session.transactions(), session.workflowRuns(), session.settings(),
                        session.credentials(), new SmtpMailSender(), clock.getZone()), System.out), clock,
                DiscoveryAdapters.production(), AnalysisAdapters.production(), MatchingAdapters.production());
        services.recorder().endInterrupted();
        return services.scheduler().runDue();
    }

    /** Without a window there is no tray either, but the user may have switched email on (SRS-6). */
    static Notifier emailing(ReportFailure report, PrintStream out) {
        return failed -> {
            try {
                report.email(failed);
            } catch (RuntimeException e) {
                out.println("The email about a failed run was not sent.");
            }
        };
    }

    static int report(Outcome outcome, PrintStream out) {
        return switch (outcome) {
            case Outcome.Ran ran -> {
                if (ran.runs().isEmpty()) {
                    out.println("Nothing was due.");
                }
                ran.runs().forEach(run -> out.println(run.workflow().label() + ": "
                        + (run.hasFailed() ? "failed. See the run log in the application." : "done.")));
                yield ran.runs().stream().anyMatch(WorkflowRun::hasFailed) ? RUN_FAILED : OK;
            }
            case Outcome.Skipped(SkipNotice.Reason reason) -> switch (reason) {
                case ALREADY_OPEN -> {
                    out.println("Skipped: the application is already open.");
                    yield OK;
                }
                case NOT_UNLOCKED -> {
                    out.println("Skipped: the passphrase is missing or wrong."
                            + " Type it when asked, or give it on the standard input.");
                    yield NOT_STARTED;
                }
            };
            case Outcome.NoVault none -> {
                out.println("No vault was found. Start the application with its window to set it up.");
                yield NOT_STARTED;
            }
            case Outcome.UpgradeFailed failed -> {
                out.println("The vault upgrade failed. The vault was put back as it was.");
                yield NOT_STARTED;
            }
        };
    }
}
