package jobassistant.ui.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import jobassistant.app.notify.ManageNotifications;
import jobassistant.app.port.VaultSession;
import jobassistant.testfixtures.FakeDesktop;
import jobassistant.testfixtures.FakeVaults;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SRS-6")
@Tag("SRS-61")
@DisplayName("Background and notification settings")
class NotificationsViewModelTest {

    private final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final FakeDesktop desktop = new FakeDesktop();

    private NotificationsViewModel open() {
        NotificationsViewModel model = new NotificationsViewModel(new ManageNotifications(vault.transactions(),
                vault.settings(), vault.credentials(), desktop), desktop, desktop::supported, Runnable::run,
                Runnable::run);
        model.load();
        return model;
    }

    private static void fillMail(NotificationsViewModel model) {
        model.address().set(" alex@example.com ");
        model.server().set("smtp.example.com");
        model.password().set("secret");
    }

    @Test
    @DisplayName("everything is off at first; tray mode and start at login are kept as soon as they are ticked")
    void desktop() {
        NotificationsViewModel model = open();
        assertThat(model.trayMode().get()).isFalse();
        assertThat(model.startAtLogin().get()).isFalse();
        assertThat(model.mailEnabled().get()).isFalse();
        assertThat(model.staysInTray()).isFalse();

        model.trayMode().set(true);
        assertThat(model.desktopStatus().get()).contains("vault unlocked");
        model.startAtLogin().set(true);

        assertThat(desktop.atLogin).isTrue();
        NotificationsViewModel again = open();
        assertThat(again.staysInTray()).isTrue();
        assertThat(again.startAtLogin().get()).isTrue();
        assertThat(again.desktopStatus().get()).isEmpty();
    }

    @Test
    @DisplayName("without a tray the window is never kept in it, and a refused login start is taken back")
    void refused() {
        NotificationsViewModel model = open();
        model.trayMode().set(true);
        desktop.traySupported = false;
        assertThat(model.staysInTray()).isFalse();
        assertThat(open().trayAvailable().get()).isFalse();

        desktop.refuse = "Windows said no";
        model.startAtLogin().set(true);

        assertThat(model.startAtLogin().get()).isFalse();
        assertThat(model.desktopStatus().get()).isEqualTo("Windows said no");
    }

    @Test
    @Tag("SRS-85")
    @DisplayName("a test email uses what is typed; the password is cleared, and never shown back")
    void testMail() {
        NotificationsViewModel model = open();
        model.sendTest();
        assertThat(model.mailStatus().get()).startsWith("Enter the mail server's name");
        fillMail(model);

        model.sendTest();

        assertThat(desktop.mails).singleElement().satisfies(mail -> {
            assertThat(mail.password()).isEqualTo("secret");
            assertThat(mail.settings().username()).isEqualTo("alex@example.com");
            assertThat(mail.settings().enabled()).isFalse();
        });
        assertThat(model.password().get()).isEmpty();
        assertThat(open().password().get()).isEmpty();
        assertThat(open().hasPassword().get()).isTrue();
        desktop.refuse = "The mail server could not be reached";
        model.sendTest();
        assertThat(model.mailStatus().get()).contains("not sent. The mail server could not be reached.");
        assertThat(model.busy().get()).isFalse();
    }

    @Test
    @DisplayName("a wrong port is refused, and removing the password switches email off")
    void portAndRemoval() {
        NotificationsViewModel model = open();
        fillMail(model);
        model.port().set("mail");
        assertThat(model.saveMail()).isFalse();
        assertThat(model.mailStatus().get()).contains("a number from 1 to 65535");
        model.port().set("465");
        model.mailEnabled().set(true);
        assertThat(model.saveMail()).isTrue();

        model.removePassword();

        assertThat(open().mailEnabled().get()).isFalse();
        assertThat(open().port().get()).isEqualTo("465");
        assertThat(model.hasPassword().get()).isFalse();
    }
}
