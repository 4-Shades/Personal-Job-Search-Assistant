package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.List;
import jobassistant.app.port.LoginStart;
import jobassistant.app.port.MailFailedException;
import jobassistant.app.port.MailSender;
import jobassistant.app.port.MailSettings;
import jobassistant.ui.DesktopAdapters;
import jobassistant.ui.tray.Tray;

/** A tray, startup apps and a mail server that only record what they are asked. */
public final class FakeDesktop implements Tray, LoginStart, MailSender {

    /** One email. */
    public record Mail(MailSettings settings, String password, String subject, String text) {
    }

    public final List<String> notifications = new ArrayList<>();
    public final List<Mail> mails = new ArrayList<>();
    public boolean traySupported = true;
    public boolean atLogin;
    /** If set, startup apps and the mail server refuse with this message. */
    public String refuse;
    public int exits;
    public Runnable open;
    public Runnable quit;

    public DesktopAdapters adapters() {
        return new DesktopAdapters(this, this, this, () -> exits++);
    }

    public boolean iconShown() {
        return open != null;
    }

    @Override
    public boolean supported() {
        return traySupported;
    }

    @Override
    public void show(Runnable openWindow, Runnable quitApplication) {
        open = openWindow;
        quit = quitApplication;
    }

    @Override
    public void notify(String title, String text) {
        notifications.add(title + ": " + text);
    }

    @Override
    public void remove() {
        open = null;
        quit = null;
    }

    @Override
    public boolean enabled() {
        return atLogin;
    }

    @Override
    public void enable(boolean on) {
        if (refuse != null) {
            throw new LoginStartException(refuse, null);
        }
        atLogin = on;
    }

    @Override
    public void send(MailSettings settings, String password, String subject, String text) {
        if (refuse != null) {
            throw new MailFailedException(refuse, null);
        }
        mails.add(new Mail(settings, password, subject, text));
    }
}
