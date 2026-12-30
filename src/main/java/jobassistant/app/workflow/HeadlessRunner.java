package jobassistant.app.workflow;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import jobassistant.app.port.AppConfigStore;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.port.SkipNotices;
import jobassistant.app.port.VaultSession;
import jobassistant.app.port.Vaults;
import jobassistant.app.setup.Unlock;
import jobassistant.app.setup.UnlockResult;
import jobassistant.domain.workflow.WorkflowRun;

/**
 * Runs what is due without a window, and closes the vault again (SRS-62). If the vault is open
 * elsewhere it does nothing and leaves a notice, since only one process may write (SRS-63).
 */
public final class HeadlessRunner {

    /** What a headless run came to. */
    public sealed interface Outcome {

        /** The runs that were due, perhaps none. */
        record Ran(List<WorkflowRun> runs) implements Outcome {

            public Ran {
                runs = List.copyOf(runs);
            }
        }

        record Skipped(SkipNotice.Reason reason) implements Outcome {
        }

        record NoVault() implements Outcome {
        }

        record UpgradeFailed(Path backup) implements Outcome {
        }
    }

    private final Vaults vaults;
    private final AppConfigStore config;
    private final SkipNotices notices;
    private final Function<VaultSession, List<WorkflowRun>> runDue;
    private final Clock clock;

    /** @param runDue does the work that is due in an open vault */
    public HeadlessRunner(Vaults vaults, AppConfigStore config, SkipNotices notices,
            Function<VaultSession, List<WorkflowRun>> runDue, Clock clock) {
        this.vaults = Objects.requireNonNull(vaults, "vaults");
        this.config = Objects.requireNonNull(config, "config");
        this.notices = Objects.requireNonNull(notices, "notices");
        this.runDue = Objects.requireNonNull(runDue, "runDue");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Outcome run(char[] passphrase) {
        UnlockResult result = new Unlock(vaults, config).unlock(passphrase);
        return switch (result) {
            case UnlockResult.Unlocked unlocked -> {
                try (VaultSession session = unlocked.session()) {
                    yield new Outcome.Ran(runDue.apply(session));
                }
            }
            case UnlockResult.InUse inUse -> skipped(SkipNotice.Reason.ALREADY_OPEN);
            case UnlockResult.WrongPassphrase wrong -> skipped(SkipNotice.Reason.NOT_UNLOCKED);
            case UnlockResult.UpgradeFailed failed -> new Outcome.UpgradeFailed(failed.backup());
            case UnlockResult.NeedsSetup setup -> new Outcome.NoVault();
        };
    }

    private Outcome skipped(SkipNotice.Reason reason) {
        config.dataFolder().ifPresent(folder -> notices.leave(folder, new SkipNotice(clock.instant(), reason)));
        return new Outcome.Skipped(reason);
    }
}
