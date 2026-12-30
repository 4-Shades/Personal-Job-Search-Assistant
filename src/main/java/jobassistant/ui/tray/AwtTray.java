package jobassistant.ui.tray;

import java.awt.AWTException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;

/** The tray through AWT, since JavaFX has none. */
public final class AwtTray implements Tray {

    private static final String NAME = "Personal Job Search Assistant";

    private TrayIcon icon;
    private boolean refused;

    @Override
    public synchronized boolean supported() {
        return !refused && !GraphicsEnvironment.isHeadless() && SystemTray.isSupported();
    }

    @Override
    public synchronized void show(Runnable open, Runnable quit) {
        if (icon != null || !supported()) {
            return;
        }
        PopupMenu menu = new PopupMenu();
        menu.add(item("Open", open));
        menu.add(item("Quit and lock the vault", quit));
        TrayIcon added = new TrayIcon(image(), NAME, menu);
        added.setImageAutoSize(true);
        added.addActionListener(event -> open.run()); // a double click on the icon, or a click on a notification
        try {
            SystemTray.getSystemTray().add(added);
            icon = added;
        } catch (AWTException e) {
            refused = true; // Closing the window then ends the application, as without a tray.
        }
    }

    @Override
    public synchronized void notify(String title, String text) {
        if (icon != null) {
            icon.displayMessage(title, text, TrayIcon.MessageType.INFO);
        }
    }

    @Override
    public synchronized void remove() {
        if (icon != null) {
            SystemTray.getSystemTray().remove(icon);
            icon = null;
        }
    }

    private static MenuItem item(String label, Runnable action) {
        MenuItem item = new MenuItem(label);
        item.addActionListener(event -> action.run());
        return item;
    }

    /** A briefcase, drawn here so that no image file is needed. */
    private static BufferedImage image() {
        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x1F6FB2));
        g.fillRoundRect(11, 4, 10, 8, 4, 4);
        g.fillRoundRect(2, 9, 28, 19, 6, 6);
        g.setColor(Color.WHITE);
        g.fillRect(13, 6, 6, 3);
        g.fillRect(2, 17, 28, 2);
        g.fillRect(14, 15, 4, 6);
        g.dispose();
        return image;
    }
}
