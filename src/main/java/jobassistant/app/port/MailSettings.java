package jobassistant.app.port;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * How to email the user (SRS-6): from their own address to the same address. The password is kept
 * apart, in the {@link CredentialStore}.
 *
 * @param username what the mail server knows the user by, often the address itself
 */
public record MailSettings(boolean enabled, String server, int port, Security security, String address,
        String username) {

    /** There is no unencrypted choice, since the password would travel readable. */
    public enum Security {
        STARTTLS, TLS
    }

    private static final Pattern SERVER = Pattern.compile("[A-Za-z0-9](?:[A-Za-z0-9.-]{0,251}[A-Za-z0-9])?");
    private static final Pattern ADDRESS = Pattern.compile("[^\\s\\p{Cntrl}@<>,;:\"()\\[\\]\\\\]{1,64}@[A-Za-z0-9.-]{1,253}");
    private static final int MAX_USER_NAME = 254;

    public MailSettings {
        Objects.requireNonNull(security, "security");
        if (!SERVER.matcher(server).matches()) {
            throw new IllegalArgumentException("Enter the mail server's name, such as smtp.example.com");
        }
        if (port < 1 || port > 65_535) {
            throw new IllegalArgumentException("The port is a number from 1 to 65535, often 587 or 465");
        }
        if (!ADDRESS.matcher(address).matches()) {
            throw new IllegalArgumentException("Enter your email address, such as name@example.com");
        }
        if (username.isBlank() || username.length() > MAX_USER_NAME
                || username.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Enter the user name for the mail server");
        }
    }
}
