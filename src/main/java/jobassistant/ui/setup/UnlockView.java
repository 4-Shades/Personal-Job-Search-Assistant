package jobassistant.ui.setup;

import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;
import jobassistant.app.port.VaultSession;

/** The unlock screen. All decisions are in {@link UnlockViewModel}. */
public final class UnlockView {

    private final VBox root;

    public UnlockView(UnlockViewModel model, Consumer<VaultSession> onUnlocked, Runnable onNeedsSetup) {
        Label folder = new Label(model.folderText());
        folder.setId("unlockFolder");
        PasswordField passphrase = new PasswordField();
        passphrase.setId("unlockPassphrase");
        passphrase.setPromptText("Passphrase");
        passphrase.setMaxWidth(320);
        Label error = new Label();
        error.setId("unlockError");
        error.textProperty().bind(model.error());
        error.setWrapText(true);
        Button unlock = new Button("Unlock");
        unlock.setId("unlock");
        unlock.setDefaultButton(true);
        unlock.disableProperty().bind(model.busy());
        unlock.setOnAction(event -> {
            char[] typed = passphrase.getText().toCharArray();
            passphrase.clear();
            model.unlock(typed, onUnlocked, onNeedsSetup);
        });
        Label title = new Label("Unlock your vault");
        title.setStyle("-fx-font-size: 18px;");
        root = new VBox(10, title, folder, passphrase, unlock, error);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(24));
    }

    public Parent root() {
        return root;
    }
}
