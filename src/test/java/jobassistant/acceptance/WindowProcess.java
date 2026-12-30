package jobassistant.acceptance;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.stage.Window;
import jobassistant.Launcher;
import jobassistant.testfixtures.VaultFixture;

/** Starts the application as a user does, with its production adapters, and unlocks the vault. */
final class WindowProcess {

    private WindowProcess() {
    }

    public static void main(String[] args) {
        Thread user = new Thread(() -> {
            try {
                until(() -> find("#unlockPassphrase") instanceof PasswordField field && unlock(field));
                until(() -> find("#mainTabs") != null);
                Thread.sleep(3_000); // The index is built and Ollama is checked in the background.
                AppProcess.readyAndWait();
                Platform.exit();
            } catch (Exception e) {
                e.printStackTrace();
                Runtime.getRuntime().halt(1);
            }
        });
        user.setDaemon(true);
        user.start();
        Launcher.main(new String[0]);
        System.exit(0);
    }

    private static boolean unlock(PasswordField field) {
        field.setText(VaultFixture.PASSPHRASE);
        ((Button) find("#unlock")).fire();
        return true;
    }

    private static Node find(String id) {
        return Window.getWindows().stream().filter(window -> window.getScene() != null)
                .map(window -> window.getScene().lookup(id)).filter(java.util.Objects::nonNull).findFirst()
                .orElse(null);
    }

    private static void until(BooleanSupplier condition) throws Exception {
        while (true) {
            var answer = new CompletableFuture<Boolean>();
            try {
                Platform.runLater(() -> answer.complete(condition.getAsBoolean()));
                if (answer.get(30, TimeUnit.SECONDS)) {
                    return;
                }
            } catch (IllegalStateException e) {
                // The toolkit has not started yet.
            }
            Thread.sleep(100);
        }
    }
}
