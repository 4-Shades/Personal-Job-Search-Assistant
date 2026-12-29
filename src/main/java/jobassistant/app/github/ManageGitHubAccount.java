package jobassistant.app.github;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import jobassistant.app.port.CredentialStore;
import jobassistant.app.port.GitHubAccount;
import jobassistant.app.port.Transactions;

/** The GitHub user name and token, kept in the vault's credential store (SRS-85). */
public final class ManageGitHubAccount {

    public static final String USERNAME = "github.username";
    public static final String TOKEN = "github.token";

    private static final Pattern USER_NAME = Pattern.compile("[A-Za-z0-9](?:[A-Za-z0-9]|-(?=[A-Za-z0-9])){0,38}");
    private static final int MAX_TOKEN_LENGTH = 255;

    private final Transactions transactions;
    private final CredentialStore credentials;

    public ManageGitHubAccount(Transactions transactions, CredentialStore credentials) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.credentials = Objects.requireNonNull(credentials, "credentials");
    }

    public Optional<GitHubAccount> account() {
        return transactions.inTransaction(() -> credentials.get(USERNAME)
                .map(username -> new GitHubAccount(username, credentials.get(TOKEN))));
    }

    /** Saves the user name, and the token unless it is blank, which keeps the stored one. */
    public void save(String username, String token) {
        String name = username == null ? "" : username.strip();
        if (!USER_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException(
                    "A GitHub user name has only letters, digits and single hyphens, up to 39 characters");
        }
        String secret = token == null ? "" : token.strip();
        if (secret.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("The token must not contain spaces");
        }
        if (secret.length() > MAX_TOKEN_LENGTH) {
            throw new IllegalArgumentException("The token is longer than GitHub tokens are");
        }
        transactions.run(() -> {
            credentials.save(USERNAME, name);
            if (!secret.isEmpty()) {
                credentials.save(TOKEN, secret);
            }
        });
    }

    public void removeToken() {
        transactions.run(() -> credentials.delete(TOKEN));
    }
}
