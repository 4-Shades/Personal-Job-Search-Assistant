package jobassistant.ui.notifications;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import jobassistant.app.notify.ManageNotifications;
import jobassistant.app.port.LoginStart;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.MailSettings.Security;
import jobassistant.ui.Async;

/** The part of Settings for tray mode, starting at login and email (SRS-6, SRS-61). */
public final class NotificationsViewModel {

    private final ManageNotifications manage;
    private final LoginStart login;
    private final Supplier<Boolean> traySupported;
    private final Executor background;
    private final Executor fx;
    private final BooleanProperty trayMode = new SimpleBooleanProperty();
    private final BooleanProperty trayAvailable = new SimpleBooleanProperty();
    private final BooleanProperty startAtLogin = new SimpleBooleanProperty();
    private final BooleanProperty loginAvailable = new SimpleBooleanProperty();
    private final ReadOnlyStringWrapper desktopStatus = new ReadOnlyStringWrapper("");
    private final BooleanProperty mailEnabled = new SimpleBooleanProperty();
    private final StringProperty server = new SimpleStringProperty("");
    private final StringProperty port = new SimpleStringProperty("587");
    private final ObjectProperty<Security> security = new SimpleObjectProperty<>(Security.STARTTLS);
    private final StringProperty address = new SimpleStringProperty("");
    private final StringProperty username = new SimpleStringProperty("");
    private final StringProperty password = new SimpleStringProperty("");
    private final BooleanProperty hasPassword = new SimpleBooleanProperty();
    private final BooleanProperty busy = new SimpleBooleanProperty();
    private final ReadOnlyStringWrapper mailStatus = new ReadOnlyStringWrapper("");
    /** True while a property shows what is stored, so that this is not taken for a click. */
    private boolean showing;

    public NotificationsViewModel(ManageNotifications manage, LoginStart login, Supplier<Boolean> traySupported,
            Executor background, Executor fx) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.login = Objects.requireNonNull(login, "login");
        this.traySupported = Objects.requireNonNull(traySupported, "traySupported");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        trayMode.addListener((observable, old, on) -> {
            if (!showing) {
                manage.saveTrayMode(on);
                desktopStatus.set(on ? "Closing the window now keeps the application running, with the vault unlocked."
                        : "Closing the window now ends the application and locks the vault.");
            }
        });
        startAtLogin.addListener((observable, old, on) -> {
            if (!showing) {
                changeLogin(on);
            }
        });
    }

    public void load() {
        trayAvailable.set(traySupported.get());
        loginAvailable.set(false);
        show(() -> trayMode.set(manage.trayMode()));
        if (login.supported()) {
            Async.run(background, fx, login::enabled, on -> {
                show(() -> startAtLogin.set(on));
                loginAvailable.set(true);
            }, failure -> desktopStatus.set(failure.getMessage()));
        }
        manage.mail().ifPresent(mail -> {
            mailEnabled.set(mail.enabled());
            server.set(mail.server());
            port.set(Integer.toString(mail.port()));
            security.set(mail.security());
            address.set(mail.address());
            username.set(mail.username().equals(mail.address()) ? "" : mail.username());
        });
        password.set("");
        hasPassword.set(manage.hasPassword());
        mailStatus.set(mailEnabled.get() ? "Email is on." : "Email is off.");
    }

    private void show(Runnable change) {
        showing = true;
        try {
            change.run();
        } finally {
            showing = false;
        }
    }

    private void changeLogin(boolean on) {
        loginAvailable.set(false);
        Async.run(background, fx, () -> {
            login.enable(on);
            return on;
        }, done -> {
            loginAvailable.set(true);
            desktopStatus.set(on ? "The application starts when you log in, and asks for the passphrase."
                    : "The application no longer starts when you log in.");
        }, failure -> {
            show(() -> startAtLogin.set(!on));
            loginAvailable.set(true);
            desktopStatus.set(failure.getMessage());
        });
    }

    /** Whether closing the window leaves the application running. */
    public boolean staysInTray() {
        return trayMode.get() && traySupported.get();
    }

    /** Saves the email settings. False if something is wrong, which {@link #mailStatus} then says. */
    public boolean saveMail() {
        try {
            String user = username.get().isBlank() ? address.get().strip() : username.get().strip();
            manage.saveMail(new MailSettings(mailEnabled.get(), server.get().strip(), portNumber(), security.get(),
                    address.get().strip(), user), password.get());
        } catch (IllegalArgumentException e) {
            mailStatus.set(e.getMessage());
            return false;
        }
        password.set("");
        hasPassword.set(true);
        mailStatus.set(mailEnabled.get() ? "Saved. Email is on; the password is kept in the encrypted vault."
                : "Saved. Email is off.");
        return true;
    }

    private int portNumber() {
        try {
            return Integer.parseInt(port.get().strip());
        } catch (NumberFormatException e) {
            return -1; // MailSettings says what a port is.
        }
    }

    /** Saves what is typed, and sends one email with it. */
    public void sendTest() {
        if (!saveMail()) {
            return;
        }
        busy.set(true);
        mailStatus.set("Sending a test email...");
        Async.run(background, fx, () -> {
            manage.sendTest();
            return true;
        }, sent -> {
            busy.set(false);
            mailStatus.set("The mail server accepted the test email.");
        }, failure -> {
            busy.set(false);
            mailStatus.set("The test email was not sent. " + failure.getMessage() + ".");
        });
    }

    public void removePassword() {
        manage.removePassword();
        hasPassword.set(false);
        mailEnabled.set(false);
        password.set("");
        mailStatus.set("The password was removed from the vault, and email is off.");
    }

    /** On the interface thread. */
    public void mailFailed(String reason) {
        mailStatus.set("The last email about a failed run was not sent. " + reason + ".");
    }

    public BooleanProperty trayMode() {
        return trayMode;
    }

    public BooleanProperty trayAvailable() {
        return trayAvailable;
    }

    public BooleanProperty startAtLogin() {
        return startAtLogin;
    }

    public BooleanProperty loginAvailable() {
        return loginAvailable;
    }

    public ReadOnlyStringProperty desktopStatus() {
        return desktopStatus.getReadOnlyProperty();
    }

    public BooleanProperty mailEnabled() {
        return mailEnabled;
    }

    public StringProperty server() {
        return server;
    }

    public StringProperty port() {
        return port;
    }

    public ObjectProperty<Security> security() {
        return security;
    }

    public StringProperty address() {
        return address;
    }

    public StringProperty username() {
        return username;
    }

    public StringProperty password() {
        return password;
    }

    public BooleanProperty hasPassword() {
        return hasPassword;
    }

    public BooleanProperty busy() {
        return busy;
    }

    public ReadOnlyStringProperty mailStatus() {
        return mailStatus.getReadOnlyProperty();
    }
}
