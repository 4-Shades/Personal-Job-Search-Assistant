package jobassistant.ui.notifications;

import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import jobassistant.app.port.MailSettings.Security;

/** Tray mode, starting at login and email, in Settings. */
public final class NotificationsView {

    private NotificationsView() {
    }

    public static VBox settings(NotificationsViewModel model) {
        CheckBox tray = new CheckBox("Keep running in the system tray when I close the window");
        tray.setId("trayMode");
        tray.selectedProperty().bindBidirectional(model.trayMode());
        tray.disableProperty().bind(model.trayAvailable().not());
        CheckBox login = new CheckBox("Start at login");
        login.setId("startAtLogin");
        login.selectedProperty().bindBidirectional(model.startAtLogin());
        login.disableProperty().bind(model.loginAvailable().not());

        CheckBox mail = new CheckBox("Email me when a scheduled run fails");
        mail.setId("mailEnabled");
        mail.selectedProperty().bindBidirectional(model.mailEnabled());
        ComboBox<Security> security = new ComboBox<>();
        security.getItems().setAll(Security.values());
        security.setId("mailSecurity");
        security.setAccessibleText("Encryption");
        security.valueProperty().bindBidirectional(model.security());
        PasswordField password = new PasswordField();
        password.setId("mailPassword");
        password.setPromptText("Leave empty to keep the saved password");
        password.textProperty().bindBidirectional(model.password());
        TextField port = field("mailPort", model.port());
        port.setPrefColumnCount(5);
        port.setAccessibleText("Port");
        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(6);
        grid.addRow(0, new Label("My email address"), field("mailAddress", model.address()));
        grid.addRow(1, new Label("Mail server"), new HBox(8, field("mailServer", model.server()), port, security));
        grid.addRow(2, new Label("User name (if not the address)"), field("mailUser", model.username()));
        grid.addRow(3, new Label("Password or app password"), password);

        Button save = button("saveMail", "Save email settings", model::saveMail);
        save.disableProperty().bind(model.busy());
        Button test = button("testMail", "Save and send a test email", model::sendTest);
        test.disableProperty().bind(model.busy());
        Button remove = button("removeMailPassword", "Remove password", model::removePassword);
        remove.disableProperty().bind(model.hasPassword().not().or(model.busy()));
        return new VBox(6, new Label("Background and notifications"), tray, login,
                status("desktopStatus", model.desktopStatus()), mail, grid, new HBox(8, save, test, remove),
                status("mailStatus", model.mailStatus()),
                text("The email goes from your address to your address. It names the workflow and the time, and nothing"
                        + " about jobs or you. The password is stored only in the encrypted vault."));
    }

    private static TextField field(String id, StringProperty value) {
        TextField field = new TextField();
        field.setId(id);
        field.textProperty().bindBidirectional(value);
        return field;
    }

    private static Button button(String id, String label, Runnable action) {
        Button button = new Button(label);
        button.setId(id);
        button.setOnAction(event -> action.run());
        return button;
    }

    private static Label status(String id, ObservableValue<String> value) {
        Label label = text("");
        label.setId(id);
        label.textProperty().bind(value);
        return label;
    }

    private static Label text(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }
}
