package jobassistant.app.port;

/** Sends one email from the user to the user. */
public interface MailSender {

    /** @throws MailFailedException with a message for the user, which never holds the password */
    void send(MailSettings settings, String password, String subject, String text);
}
