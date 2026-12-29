package jobassistant.app.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Optional;
import jobassistant.app.port.GitHubAccount;
import jobassistant.testfixtures.GitHubFixtures;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryCredentialStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The GitHub account in Settings: user name and token, kept in the vault (SRS-85). */
@Tag("usecase")
@Tag("SRS-85")
@DisplayName("Manage GitHub account")
class ManageGitHubAccountTest {

    private final InMemoryCredentialStore credentials = new InMemoryCredentialStore();
    private final ManageGitHubAccount manage = new ManageGitHubAccount(new ImmediateTransactions(), credentials);

    @Test
    @DisplayName("there is no account until one is saved")
    void none() {
        assertThat(manage.account()).isEmpty();
    }

    @Test
    @DisplayName("the user name and token are saved in the credential store")
    void saves() {
        manage.save(" " + GitHubFixtures.USER + " ", GitHubFixtures.TOKEN);

        assertThat(manage.account()).hasValue(new GitHubAccount(GitHubFixtures.USER, Optional.of(GitHubFixtures.TOKEN)));
        assertThat(credentials.get(ManageGitHubAccount.TOKEN)).hasValue(GitHubFixtures.TOKEN);
    }

    @Test
    @DisplayName("saving with the token field empty keeps the stored token")
    void blankTokenKeepsStored() {
        manage.save(GitHubFixtures.USER, GitHubFixtures.TOKEN);

        manage.save("another-user", "");

        assertThat(manage.account()).hasValue(new GitHubAccount("another-user", Optional.of(GitHubFixtures.TOKEN)));
    }

    @Test
    @DisplayName("the token can be removed, leaving the user name")
    void removeToken() {
        manage.save(GitHubFixtures.USER, GitHubFixtures.TOKEN);

        manage.removeToken();

        assertThat(manage.account()).hasValue(new GitHubAccount(GitHubFixtures.USER, Optional.empty()));
        assertThat(credentials.get(ManageGitHubAccount.TOKEN)).isEmpty();
    }

    @Test
    @DisplayName("a user name GitHub would not allow is refused")
    void badUserName() {
        assertThatIllegalArgumentException().isThrownBy(() -> manage.save("bad name!", ""))
                .withMessage("A GitHub user name has only letters, digits and single hyphens, up to 39 characters");
    }

    @Test
    @DisplayName("a token with spaces is refused")
    void badToken() {
        assertThatIllegalArgumentException().isThrownBy(() -> manage.save(GitHubFixtures.USER, "two words"))
                .withMessage("The token must not contain spaces");
    }

    @Test
    @DisplayName("the account's text form never shows the token")
    void tokenHidden() {
        assertThat(new GitHubAccount(GitHubFixtures.USER, Optional.of(GitHubFixtures.TOKEN)).toString())
                .doesNotContain(GitHubFixtures.TOKEN).contains("token saved");
    }
}
