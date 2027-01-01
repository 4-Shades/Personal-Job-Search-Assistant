package jobassistant.infra.desktop;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.Objects;
import jobassistant.app.port.PageNotOpenedException;
import jobassistant.app.port.PageOpener;

/**
 * Opens web pages in the user's default browser (SRS-48). Any other kind of address is refused,
 * because the system would start whatever program is registered for it.
 */
public final class BrowserPageOpener implements PageOpener {

    /** Hands an address to the system. */
    @FunctionalInterface
    interface Launcher {
        void launch(URI address) throws IOException;
    }

    private final Launcher launcher;

    public BrowserPageOpener() {
        this(address -> {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                throw new IOException("This system cannot open a browser");
            }
            Desktop.getDesktop().browse(address);
        });
    }

    BrowserPageOpener(Launcher launcher) {
        this.launcher = Objects.requireNonNull(launcher, "launcher");
    }

    @Override
    public void open(URI page) {
        String scheme = page.getScheme();
        if (page.getHost() == null || !("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))) {
            throw new PageNotOpenedException("The job's address is not a web page, so it was not opened.", null);
        }
        try {
            launcher.launch(page);
        } catch (IOException | RuntimeException e) {
            throw new PageNotOpenedException("The browser could not be opened. Open this address yourself: " + page, e);
        }
    }
}
