package jobassistant.app.notify;

import java.util.Objects;
import java.util.Optional;
import jobassistant.app.port.CredentialStore;
import jobassistant.app.port.MailSender;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.Transactions;

/** The user's choices for the tray and for email. The mail password is kept in the vault only (SRS-85). */
public final class ManageNotifications {

    public static final String PASSWORD = "mail.password";

    private static final int MAX_PASSWORD = 1_000;

    private final Transactions transactions;
    private final SettingsRepository settings;
    private final CredentialStore credentials;
    private final MailSender sender;

    public ManageNotifications(Transactions transactions, SettingsRepository settings, CredentialStore credentials,
            MailSender sender) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.credentials = Objects.requireNonNull(credentials, "credentials");
        this.sender = Objects.requireNonNull(sender, "sender");
    }

    public boolean trayMode() {
        return transactions.inTransaction(settings::trayMode);
    }

    public void saveTrayMode(boolean on) {
        transactions.run(() -> settings.saveTrayMode(on));
    }

    public Optional<MailSettings> mail() {
        return transactions.inTransaction(settings::mail);
    }

    public boolean hasPassword() {
        return transactions.inTransaction(() -> credentials.get(PASSWORD)).isPresent();
    }

    /**
     * Saves the settings, and the password unless it is empty, which keeps the stored one.
     *
     * @throws IllegalArgumentException with a message for the user
     */
    public void saveMail(MailSettings mail, String password) {
        if (password.length() > MAX_PASSWORD) {
            throw new IllegalArgumentException("The password is too long");
        }
        transactions.run(() -> {
            // A password is for one server and user: it must not go to another because a field was changed.
            boolean sameAccount = settings.mail().filter(old -> old.server().equalsIgnoreCase(mail.server())
                    && old.username().equals(mail.username())).isPresent();
            if (password.isEmpty() && !(sameAccount && credentials.get(PASSWORD).isPresent())) {
                throw new IllegalArgumentException("Enter the password for this mail server and user name");
            }
            settings.saveMail(mail);
            if (!password.isEmpty()) {
                credentials.save(PASSWORD, password);
            }
        });
    }

    /** Also switches email off, since it cannot be sent without a password. */
    public void removePassword() {
        transactions.run(() -> {
            credentials.delete(PASSWORD);
            settings.mail().ifPresent(mail -> settings.saveMail(new MailSettings(false, mail.server(), mail.port(),
                    mail.security(), mail.address(), mail.username())));
        });
    }

    /**
     * Sends a test with the saved settings, also while email is switched off, because the user asks for it.
     *
     * @throws jobassistant.app.port.MailFailedException with a message for the user
     */
    public void sendTest() {
        MailSettings mail = mail().orElseThrow(() -> new IllegalStateException("No mail settings are saved"));
        String password = transactions.inTransaction(() -> credentials.get(PASSWORD))
                .orElseThrow(() -> new IllegalStateException("No mail password is saved"));
        sender.send(mail, password, "Test from the Personal Job Search Assistant",
                "Email notifications work. You get one when a scheduled run fails.");
    }
}
