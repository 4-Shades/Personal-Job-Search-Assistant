package jobassistant.ui;

import java.util.Objects;
import javafx.application.Platform;
import jobassistant.app.port.LoginStart;
import jobassistant.app.port.MailSender;
import jobassistant.app.port.PageOpener;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.desktop.BrowserPageOpener;
import jobassistant.infra.desktop.WindowsLoginStart;
import jobassistant.infra.mail.SmtpMailSender;
import jobassistant.ui.tray.AwtTray;
import jobassistant.ui.tray.Tray;

/**
 * What the application uses to run in the background and tell the user (SRS-6, SRS-61), and to open
 * an application page (SRS-48).
 *
 * @param pages shows a web page in the browser
 * @param exit ends the application, once the window is closed and does not stay in the tray
 */
public record DesktopAdapters(Tray tray, LoginStart loginStart, MailSender mail, PageOpener pages,
        Runnable exit) {

    public DesktopAdapters {
        Objects.requireNonNull(tray, "tray");
        Objects.requireNonNull(loginStart, "loginStart");
        Objects.requireNonNull(mail, "mail");
        Objects.requireNonNull(pages, "pages");
        Objects.requireNonNull(exit, "exit");
    }

    public static DesktopAdapters production() {
        return new DesktopAdapters(new AwtTray(),
                WindowsLoginStart.production(PropertiesAppConfigStore.defaultFolder()), new SmtpMailSender(),
                new BrowserPageOpener(), Platform::exit);
    }
}
