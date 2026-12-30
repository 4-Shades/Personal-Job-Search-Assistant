package jobassistant.infra.mail;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Properties;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocketFactory;
import jobassistant.app.port.MailFailedException;
import jobassistant.app.port.MailSender;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.MailSettings.Security;

/**
 * Sends over SMTP. The connection is encrypted before anything else is sent, and the server must prove
 * its name; otherwise nothing is sent, not even the user name.
 */
public final class SmtpMailSender implements MailSender {

    private static final String TIMEOUT_MILLIS = "15000";

    private final SSLSocketFactory sockets;

    public SmtpMailSender() {
        this((SSLSocketFactory) SSLSocketFactory.getDefault());
    }

    /** @param sockets decides which servers are trusted; tests pass one that trusts theirs */
    SmtpMailSender(SSLSocketFactory sockets) {
        this.sockets = sockets;
    }

    @Override
    public void send(MailSettings settings, String password, String subject, String text) {
        Session session = Session.getInstance(properties(settings));
        try {
            MimeMessage message = new MimeMessage(session);
            InternetAddress user = new InternetAddress(settings.address());
            message.setFrom(user);
            message.setRecipient(Message.RecipientType.TO, user);
            message.setSubject(subject, StandardCharsets.UTF_8.name());
            message.setText(text, StandardCharsets.UTF_8.name());
            message.setSentDate(new Date());
            message.saveChanges();
            try (Transport transport = session.getTransport("smtp")) {
                transport.connect(settings.server(), settings.port(), settings.username(), password);
                transport.sendMessage(message, message.getAllRecipients());
            }
        } catch (MessagingException e) {
            throw new MailFailedException(reason(e), e);
        }
    }

    private Properties properties(MailSettings settings) {
        Properties properties = new Properties();
        properties.put("mail.smtp.auth", "true");
        properties.put("mail.smtp.ssl.enable", Boolean.toString(settings.security() == Security.TLS));
        properties.put("mail.smtp.starttls.enable", Boolean.toString(settings.security() == Security.STARTTLS));
        properties.put("mail.smtp.starttls.required", Boolean.toString(settings.security() == Security.STARTTLS));
        properties.put("mail.smtp.ssl.checkserveridentity", "true");
        properties.put("mail.smtp.ssl.socketFactory", sockets);
        properties.put("mail.smtp.connectiontimeout", TIMEOUT_MILLIS);
        properties.put("mail.smtp.timeout", TIMEOUT_MILLIS);
        properties.put("mail.smtp.writetimeout", TIMEOUT_MILLIS);
        // Otherwise the greeting and the message id carry this computer's name and Windows user name.
        properties.put("mail.smtp.localhost", "localhost");
        properties.put("mail.from", settings.address());
        return properties;
    }

    private static String reason(MessagingException failure) {
        for (Throwable cause = failure; cause != null; cause = next(cause)) {
            if (cause instanceof AuthenticationFailedException) {
                return "The mail server refused the user name or password. Some providers need an app password";
            }
            if (cause instanceof SSLException || String.valueOf(cause.getMessage()).contains("STARTTLS")) {
                return "No secure connection to the mail server could be made, so nothing was sent";
            }
            if (cause instanceof UnknownHostException || cause instanceof ConnectException
                    || cause instanceof SocketTimeoutException) {
                return "The mail server could not be reached";
            }
        }
        return "The mail server did not accept the message";
    }

    private static Throwable next(Throwable failure) {
        return failure instanceof MessagingException mail && mail.getNextException() != null ? mail.getNextException()
                : failure.getCause();
    }
}
