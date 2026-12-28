package jobassistant.ui.setup;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.app.setup.CompleteSetup;
import jobassistant.app.setup.SetupRequest;
import jobassistant.app.setup.SetupResult;
import jobassistant.ui.Async;

/**
 * The first-run wizard (SRS-57): check Ollama, choose the data folder, create the passphrase.
 * Ollama does not have to be ready to go on (V14).
 */
public final class SetupViewModel {

    /** The steps, in order. */
    public enum Step {
        OLLAMA,
        DATA_FOLDER,
        PASSPHRASE
    }

    /** SRS-59. */
    public static final String NO_RECOVERY_WARNING = "Your passphrase cannot be recovered. If you lose it, nobody,"
            + " including you, can open the data in this vault.";

    /** SRS-59, decision D1: full export comes later, in Settings. */
    public static final String EXPORT_NOTE = "To keep a copy of your data outside the vault, use the data export"
            + " in Settings when it is available. It is not available yet.";

    public static final String UNDERSTOOD_LABEL = "I understand that a lost passphrase cannot be recovered";

    private final CompleteSetup setup;
    private final Executor background;
    private final Executor fx;
    private final OllamaCheckViewModel ollama;
    private final ObjectProperty<Step> step = new SimpleObjectProperty<>(Step.OLLAMA);
    private final StringProperty dataFolder = new SimpleStringProperty();
    private final StringProperty error = new SimpleStringProperty("");
    private final BooleanProperty understood = new SimpleBooleanProperty();
    private final BooleanProperty busy = new SimpleBooleanProperty();
    private final BooleanProperty existingVaultFound = new SimpleBooleanProperty();

    /** @param notice shown first, such as why a remembered folder was not used; may be null */
    public SetupViewModel(CompleteSetup setup, CheckOllama checkOllama, Executor background, Executor fx,
            Path suggestedDataFolder, String notice) {
        this.setup = Objects.requireNonNull(setup, "setup");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.ollama = new OllamaCheckViewModel(checkOllama::check, background, fx, OllamaEndpoint.defaults());
        dataFolder.set(suggestedDataFolder.toString());
        error.set(notice == null ? "" : notice);
    }

    /** Runs the first Ollama check. */
    public void start() {
        ollama.check();
    }

    public OllamaCheckViewModel ollama() {
        return ollama;
    }

    public ObjectProperty<Step> step() {
        return step;
    }

    public StringProperty dataFolder() {
        return dataFolder;
    }

    public StringProperty error() {
        return error;
    }

    public BooleanProperty understood() {
        return understood;
    }

    public BooleanProperty busy() {
        return busy;
    }

    public BooleanProperty existingVaultFound() {
        return existingVaultFound;
    }

    public void next() {
        error.set("");
        switch (step.get()) {
            case OLLAMA -> {
                if (ollama.endpoint(error::set).isPresent()) {
                    step.set(Step.DATA_FOLDER);
                }
            }
            case DATA_FOLDER -> {
                Optional<Path> folder = folder();
                if (folder.isEmpty()) {
                    return;
                }
                boolean holdsVault = setup.holdsVault(folder.get());
                existingVaultFound.set(holdsVault);
                if (holdsVault) {
                    error.set("This folder already holds a vault. Use it and unlock it, or choose another folder.");
                } else {
                    step.set(Step.PASSPHRASE);
                }
            }
            case PASSPHRASE -> {
                // Finish is the last action.
            }
        }
    }

    public void back() {
        error.set("");
        switch (step.get()) {
            case OLLAMA -> {
                // Already at the start.
            }
            case DATA_FOLDER -> step.set(Step.OLLAMA);
            case PASSPHRASE -> step.set(Step.DATA_FOLDER);
        }
    }

    /** Creates the vault. The arrays are overwritten once used. */
    public void finish(char[] passphrase, char[] confirmation, Consumer<VaultSession> onDone) {
        error.set("");
        Optional<Path> folder = folder();
        Optional<OllamaEndpoint> endpoint = ollama.endpoint(error::set);
        if (folder.isEmpty() || endpoint.isEmpty()) {
            wipe(passphrase, confirmation);
            return;
        }
        SetupRequest request = new SetupRequest(folder.get(), passphrase, confirmation, understood.get(), endpoint.get());
        busy.set(true);
        Async.run(background, fx, () -> {
            try {
                return setup.complete(request);
            } finally {
                wipe(passphrase, confirmation);
            }
        }, result -> {
            busy.set(false);
            switch (result) {
                case SetupResult.Completed completed -> onDone.accept(completed.session());
                case SetupResult.Refused refused -> error.set(refused.reason());
            }
        }, failure -> {
            busy.set(false);
            error.set("Setup failed: " + failure.getMessage());
        });
    }

    /** Remembers the folder's existing vault, then hands over to the unlock screen. */
    public void useExistingVault(Consumer<Path> onUnlock) {
        folder().filter(setup::useExisting).ifPresent(onUnlock);
    }

    private Optional<Path> folder() {
        String text = dataFolder.get() == null ? "" : dataFolder.get().strip();
        if (text.isEmpty()) {
            error.set("Choose a data folder");
            return Optional.empty();
        }
        try {
            return Optional.of(Path.of(text));
        } catch (InvalidPathException e) {
            error.set("This is not a valid folder");
            return Optional.empty();
        }
    }

    private static void wipe(char[]... secrets) {
        for (char[] secret : secrets) {
            Arrays.fill(secret, '\0');
        }
    }
}
