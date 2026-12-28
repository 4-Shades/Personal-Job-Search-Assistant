package jobassistant.ui.setup;

import java.io.File;
import java.nio.file.Path;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import jobassistant.app.port.VaultSession;
import jobassistant.ui.setup.SetupViewModel.Step;

/** The first-run wizard. All decisions are in {@link SetupViewModel}. */
public final class SetupView {

    private final SetupViewModel model;
    private final Consumer<VaultSession> onDone;
    private final Consumer<Path> onUnlockExisting;
    private final BorderPane root = new BorderPane();

    public SetupView(SetupViewModel model, Consumer<VaultSession> onDone, Consumer<Path> onUnlockExisting) {
        this.model = model;
        this.onDone = onDone;
        this.onUnlockExisting = onUnlockExisting;

        Label error = new Label();
        error.setId("setupError");
        error.setWrapText(true);
        error.textProperty().bind(model.error());

        Button back = new Button("Back");
        back.setId("back");
        back.setOnAction(event -> model.back());
        back.disableProperty().bind(model.step().isEqualTo(Step.OLLAMA).or(model.busy()));
        Button next = new Button("Next");
        next.setId("next");
        next.setDefaultButton(true);
        next.setOnAction(event -> model.next());
        next.visibleProperty().bind(model.step().isNotEqualTo(Step.PASSPHRASE));
        next.managedProperty().bind(next.visibleProperty());

        VBox bottom = new VBox(8, error, new HBox(8, back, next));
        bottom.setPadding(new Insets(12));
        root.setBottom(bottom);
        root.setPadding(new Insets(12));
        model.step().addListener((observable, old, step) -> show(step));
        show(model.step().get());
    }

    public Parent root() {
        return root;
    }

    private void show(Step step) {
        root.setCenter(switch (step) {
            case OLLAMA -> ollamaStep();
            case DATA_FOLDER -> folderStep();
            case PASSPHRASE -> passphraseStep();
        });
    }

    private Parent ollamaStep() {
        Label intro = new Label("Step 1 of 3: Ollama. The assistant uses a local Ollama model for its analysis."
                + " You can finish setup without it and set it up later.");
        intro.setWrapText(true);
        return new VBox(8, title("Set up the assistant"), intro,
                OllamaCheckView.status(model.ollama(), "ollama"),
                OllamaCheckView.settings(model.ollama(), "ollama", "Check again"));
    }

    private Parent folderStep() {
        Label intro = new Label("Step 2 of 3: data folder. Your encrypted vault is stored here.");
        intro.setWrapText(true);
        TextField folder = new TextField();
        folder.setId("dataFolder");
        folder.textProperty().bindBidirectional(model.dataFolder());
        Button browse = new Button("Browse...");
        browse.setId("browse");
        browse.setOnAction(event -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("Choose the data folder");
            File chosen = chooser.showDialog(root.getScene().getWindow());
            if (chosen != null) {
                model.dataFolder().set(chosen.getPath());
            }
        });
        Button useExisting = new Button("Use this vault and unlock it");
        useExisting.setId("useExisting");
        useExisting.visibleProperty().bind(model.existingVaultFound());
        useExisting.setOnAction(event -> model.useExistingVault(onUnlockExisting));
        model.dataFolder().addListener((observable, old, text) -> model.existingVaultFound().set(false));
        HBox.setHgrow(folder, javafx.scene.layout.Priority.ALWAYS);
        return new VBox(8, title("Data folder"), intro, new HBox(8, folder, browse), useExisting);
    }

    private Parent passphraseStep() {
        Label intro = new Label("Step 3 of 3: passphrase. It must have at least 12 characters.");
        PasswordField passphrase = new PasswordField();
        passphrase.setId("passphrase");
        passphrase.setPromptText("Passphrase");
        PasswordField confirmation = new PasswordField();
        confirmation.setId("confirmation");
        confirmation.setPromptText("Type it again");
        Label warning = new Label(SetupViewModel.NO_RECOVERY_WARNING);
        warning.setId("noRecoveryWarning");
        warning.setWrapText(true);
        warning.setStyle("-fx-font-weight: bold;");
        Label export = new Label(SetupViewModel.EXPORT_NOTE);
        export.setId("exportNote");
        export.setWrapText(true);
        CheckBox understood = new CheckBox(SetupViewModel.UNDERSTOOD_LABEL);
        understood.setId("understood");
        understood.selectedProperty().bindBidirectional(model.understood());
        Button finish = new Button("Create the vault");
        finish.setId("finish");
        finish.setDefaultButton(true);
        finish.disableProperty().bind(model.busy());
        finish.setOnAction(event -> {
            char[] typed = passphrase.getText().toCharArray();
            char[] again = confirmation.getText().toCharArray();
            passphrase.clear();
            confirmation.clear();
            model.finish(typed, again, onDone);
        });
        return new VBox(8, title("Passphrase"), intro, passphrase, confirmation, warning, export, understood, finish);
    }

    private static Label title(String text) {
        Label title = new Label(text);
        title.setStyle("-fx-font-size: 18px;");
        return title;
    }
}
