package jobassistant.ui.setup;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.Unlock;
import jobassistant.app.setup.UnlockResult;
import jobassistant.ui.Async;

/** The unlock screen (SRS-58). Unlocking runs in the background: key stretching takes about half a second. */
public final class UnlockViewModel {

    private final Unlock unlock;
    private final Executor background;
    private final Executor fx;
    private final Path folder;
    private final StringProperty error = new SimpleStringProperty("");
    private final BooleanProperty busy = new SimpleBooleanProperty();

    public UnlockViewModel(Unlock unlock, Executor background, Executor fx, Path folder) {
        this.unlock = Objects.requireNonNull(unlock, "unlock");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.folder = Objects.requireNonNull(folder, "folder");
    }

    public String folderText() {
        return "Vault in " + folder;
    }

    public StringProperty error() {
        return error;
    }

    public BooleanProperty busy() {
        return busy;
    }

    /** The array is overwritten once used. */
    public void unlock(char[] passphrase, Consumer<VaultSession> onUnlocked, Runnable onNeedsSetup) {
        error.set("");
        busy.set(true);
        Async.run(background, fx, () -> {
            try {
                return unlock.unlock(passphrase);
            } finally {
                Arrays.fill(passphrase, '\0');
            }
        }, result -> {
            busy.set(false);
            switch (result) {
                case UnlockResult.Unlocked unlocked -> onUnlocked.accept(unlocked.session());
                case UnlockResult.WrongPassphrase wrong -> error.set("The passphrase is wrong");
                case UnlockResult.InUse inUse -> error.set("The vault is already open: in another window, in the"
                        + " system tray, or in a scheduled run. Use the icon in the tray, or close it there and unlock"
                        + " again.");
                case UnlockResult.UpgradeFailed failed -> error.set("The vault upgrade failed. The vault was put back"
                        + " as it was, and a copy from before the upgrade is at " + failed.backup());
                case UnlockResult.NeedsSetup needsSetup -> onNeedsSetup.run();
            }
        }, failure -> {
            busy.set(false);
            error.set("The vault could not be opened: " + failure.getMessage());
        });
    }
}
