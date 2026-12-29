package jobassistant.ui;

import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.testfx.api.FxRobot;

/** Keyboard helpers for the TestFX wiring tests (SRS-72). */
final class Keys {

    private static final int MAX_TABS = 80;

    private Keys() {
    }

    /** Presses Tab until the node with the id has focus: proves it can be reached by keyboard. */
    static void tabTo(FxRobot robot, Stage stage, String id) {
        for (int i = 0; i < MAX_TABS; i++) {
            Node focused = stage.getScene().getFocusOwner();
            if (focused != null && id.equals("#" + focused.getId())) {
                return;
            }
            robot.type(KeyCode.TAB);
        }
        throw new AssertionError(id + " was not reached with " + MAX_TABS + " presses of Tab");
    }
}
