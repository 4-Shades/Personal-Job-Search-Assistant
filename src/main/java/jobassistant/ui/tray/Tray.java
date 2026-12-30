package jobassistant.ui.tray;

/** The application's icon in the system tray. */
public interface Tray {

    /** False if this system has no tray, or it did not take the icon. */
    boolean supported();

    /** Shows the icon. Opening and quitting can be called on any thread. */
    void show(Runnable open, Runnable quit);

    void notify(String title, String text);

    void remove();
}
