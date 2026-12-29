package jobassistant.ui.github;

import java.util.Objects;
import java.util.Optional;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import jobassistant.app.github.ManageGitHubAccount;
import jobassistant.app.port.GitHubAccount;

/** The GitHub part of Settings. The token is never shown back; the field is cleared once saved (SRS-85). */
public final class GitHubSettingsViewModel {

    private final ManageGitHubAccount manage;
    private final StringProperty username = new SimpleStringProperty("");
    private final StringProperty token = new SimpleStringProperty("");
    private final StringProperty status = new SimpleStringProperty("");
    private final BooleanProperty hasToken = new SimpleBooleanProperty();

    public GitHubSettingsViewModel(ManageGitHubAccount manage) {
        this.manage = Objects.requireNonNull(manage, "manage");
    }

    public void load() {
        Optional<GitHubAccount> account = manage.account();
        username.set(account.map(GitHubAccount::username).orElse(""));
        token.set("");
        hasToken.set(account.flatMap(GitHubAccount::token).isPresent());
        status.set(account.isEmpty() ? "No GitHub account saved"
                : hasToken.get() ? "A token is saved in the vault"
                        : "No token is saved, so only public repositories can be read.");
    }

    public StringProperty username() {
        return username;
    }

    /** What the user types in the token field; cleared once saved. */
    public StringProperty token() {
        return token;
    }

    public StringProperty status() {
        return status;
    }

    public BooleanProperty hasToken() {
        return hasToken;
    }

    public void save() {
        try {
            manage.save(username.get(), token.get());
        } catch (IllegalArgumentException e) {
            status.set(e.getMessage());
            return;
        }
        token.set("");
        hasToken.set(manage.account().flatMap(GitHubAccount::token).isPresent());
        status.set(hasToken.get() ? "Saved. The token is kept in the encrypted vault."
                : "Saved. No token is saved, so only public repositories can be read.");
    }

    public void removeToken() {
        manage.removeToken();
        hasToken.set(false);
        status.set("The token was removed from the vault");
    }
}
