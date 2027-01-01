package jobassistant.testfixtures;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import jobassistant.app.port.LoginStart;
import jobassistant.app.port.MailFailedException;
import jobassistant.app.port.MailSender;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.PageNotOpenedException;
import jobassistant.app.port.PageOpener;
import jobassistant.ui.DesktopAdapters;
import jobassistant.ui.tray.Tray;

/** A tray, startup apps, a mail server and a browser that only record what they are asked. */
public final class FakeDesktop implements Tray, LoginStart, MailSender, PageOpener {

    /** One email. */
    public record Mail(MailSettings settings, String password, String subject, String text) {
    }

    public final List<String> notifications = new ArrayList<>();
    public final List<Mail> mails = new ArrayList<>();
    public final List<URI> pages = new ArrayList<>();
    public boolean traySupported = true;
    public boolean atLogin;
    /** If set, startup apps, the mail server and the browser refuse with this message. */
    public String refuse;
    public int exits;
    public Runnable open;
    public Runnable quit;

    public DesktopAdapters adapters() {
        return new DesktopAdapters(this, this, this, this, () -> exits++);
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
    public void open(URI page) {
        if (refuse != null) {
            throw new PageNotOpenedException(refuse, null);
        }
        pages.add(page);
    }

    @Override
    public void send(MailSettings settings, String password, String subject, String text) {
        if (refuse != null) {
            throw new MailFailedException(refuse, null);
        }
        mails.add(new Mail(settings, password, subject, text));
    }
}
