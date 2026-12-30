package jobassistant.ui;

import java.nio.file.Path;
import javafx.application.Application;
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

    @Override
    public void start(Stage primaryStage) {
        start(primaryStage, Wiring.production());
    }

    /** Starts with the given adapters; tests pass their own. */
    public void start(Stage primaryStage, Wiring adapters) {
        this.stage = primaryStage;
        this.wiring = adapters;
        stage.setTitle(TITLE);
        stage.setOnHidden(event -> lock());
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
                wiring.automation(), wiring.background(), wiring.fx());
        show(new MainView(main, wiring.importPicker(), wiring.savePicker()).root());
        main.start();
    }

    private void show(Parent root) {
        stage.setScene(new Scene(root, WIDTH, HEIGHT));
    }

    private void lock() {
        if (main != null) {
            main.close();
            main = null;
        }
    }
}
