package jobassistant.ui;

import java.nio.file.Path;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.app.setup.CompleteSetup;
import jobassistant.app.setup.StartState;
import jobassistant.app.setup.Unlock;
import jobassistant.ui.main.MainView;
import jobassistant.ui.main.MainViewModel;
import jobassistant.ui.setup.SetupView;
import jobassistant.ui.setup.SetupViewModel;
import jobassistant.ui.setup.UnlockView;
import jobassistant.ui.setup.UnlockViewModel;

/** The application: first run goes to setup, later runs to unlock, then to the main window. */
public class JobAssistantApp extends Application {

    public static final String TITLE = "Personal Job Search Assistant";

    static final double WIDTH = 1024;
    static final double HEIGHT = 720;

    private Stage stage;
    private Wiring wiring;
    private MainViewModel main;
    private boolean quitting;
    private boolean toldAboutTray;

    @Override
    public void start(Stage primaryStage) {
        Platform.setImplicitExit(false); // A closed window can stay in the tray (SRS-61).
        start(primaryStage, Wiring.production());
    }

    /** Starts with the given adapters; tests pass their own. */
    public void start(Stage primaryStage, Wiring adapters) {
        this.stage = primaryStage;
        this.wiring = adapters;
        stage.setTitle(TITLE);
        stage.setOnHidden(event -> closed());
        switch (new Unlock(wiring.vaults(), wiring.config()).start()) {
            case StartState.NeedsSetup setup -> showSetup(setup.notice());
            case StartState.NeedsUnlock unlock -> showUnlock(unlock.dataFolder());
        }
        stage.show();
    }

    @Override
    public void stop() {
        lock();
    }

    private void showSetup(String notice) {
        SetupViewModel model = new SetupViewModel(new CompleteSetup(wiring.vaults(), wiring.config()),
                new CheckOllama(wiring.health()), wiring.background(), wiring.fx(), wiring.suggestedDataFolder(),
                notice);
        show(new SetupView(model, this::showMain, this::showUnlock).root());
        model.start();
    }

    private void showUnlock(Path folder) {
        UnlockViewModel model = new UnlockViewModel(new Unlock(wiring.vaults(), wiring.config()),
                wiring.background(), wiring.fx(), folder);
        show(new UnlockView(model, this::showMain, () -> showSetup(null)).root());
    }

    private void showMain(VaultSession session) {
        main = new MainViewModel(session, new CheckOllama(wiring.health()), wiring.documentReader(),
                wiring.github(), wiring.clock(), wiring.discovery(), wiring.analysis(), wiring.matching(),
                wiring.automation(), wiring.desktop(), wiring.background(), wiring.fx());
        show(new MainView(main, wiring.importPicker(), wiring.savePicker()).root());
        wiring.desktop().tray().show(() -> wiring.fx().execute(this::open), () -> wiring.fx().execute(this::quit));
        main.start();
    }

    private void show(Parent root) {
        stage.setScene(new Scene(root, WIDTH, HEIGHT));
    }

    /** The window was closed: stay in the tray if the user wants that, or end. */
    private void closed() {
        if (!quitting && main != null && main.notifications().staysInTray()) {
            if (!toldAboutTray) {
                toldAboutTray = true;
                wiring.desktop().tray().notify("Still running", "Scheduled runs go on, and the vault stays unlocked."
                        + " Use this icon to open the window or to quit.");
            }
            return;
        }
        try {
            lock();
        } finally {
            wiring.desktop().exit().run();
        }
    }

    private void open() {
        stage.show();
        stage.setIconified(false);
        stage.toFront();
        stage.requestFocus();
    }

    private void quit() {
        quitting = true;
        if (stage.isShowing()) {
            stage.hide(); // calls closed()
        } else {
            closed();
        }
    }

    private void lock() {
        if (main != null) {
            MainViewModel closing = main;
            main = null;
            wiring.desktop().tray().remove();
            closing.close();
        }
    }
}
