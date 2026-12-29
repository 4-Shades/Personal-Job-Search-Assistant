package jobassistant.ui.github;

import static org.assertj.core.api.Assertions.assertThat;

import jobassistant.app.github.ManageGitHubAccount;
import jobassistant.testfixtures.GitHubFixtures;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryCredentialStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The GitHub part of Settings (SRS-85): the token is never shown back. */
@Tag("unit")
@Tag("SRS-85")
@DisplayName("GitHub settings view model")
class GitHubSettingsViewModelTest {

    private final InMemoryCredentialStore credentials = new InMemoryCredentialStore();
    private GitHubSettingsViewModel model;

    @BeforeEach
    void create() {
        model = new GitHubSettingsViewModel(new ManageGitHubAccount(new ImmediateTransactions(), credentials));
        model.load();
    }

    @Test
    @DisplayName("with no account saved, says so")
    void nothingSaved() {
        assertThat(model.status().get()).isEqualTo("No GitHub account saved");
        assertThat(model.hasToken().get()).isFalse();
    }

    @Test
    @DisplayName("saving stores the account, clears the token field, and says where the token is")
    void saves() {
        model.username().set(GitHubFixtures.USER);
        model.token().set(GitHubFixtures.TOKEN);

        model.save();

        assertThat(credentials.get(ManageGitHubAccount.TOKEN)).hasValue(GitHubFixtures.TOKEN);
        assertThat(model.token().get()).isEmpty();
        assertThat(model.status().get()).isEqualTo("Saved. The token is kept in the encrypted vault.");
        assertThat(model.hasToken().get()).isTrue();
    }

    @Test
    @DisplayName("loading shows the user name but never the token")
    void loadHidesToken() {
        new ManageGitHubAccount(new ImmediateTransactions(), credentials).save(GitHubFixtures.USER, GitHubFixtures.TOKEN);

        model.load();

        assertThat(model.username().get()).isEqualTo(GitHubFixtures.USER);
        assertThat(model.token().get()).isEmpty();
        assertThat(model.status().get()).isEqualTo("A token is saved in the vault");
    }

    @Test
    @DisplayName("without a token, says only public repositories can be read")
    void publicOnly() {
        model.username().set(GitHubFixtures.USER);

        model.save();

        assertThat(model.status().get())
                .isEqualTo("Saved. No token is saved, so only public repositories can be read.");
    }

    @Test
    @DisplayName("a refused value is explained and nothing is saved")
    void refused() {
        model.username().set("bad name!");

        model.save();

        assertThat(model.status().get()).startsWith("A GitHub user name has only");
        assertThat(credentials.get(ManageGitHubAccount.USERNAME)).isEmpty();
    }

    @Test
    @DisplayName("the token can be removed")
    void remove() {
        model.username().set(GitHubFixtures.USER);
        model.token().set(GitHubFixtures.TOKEN);
        model.save();

        model.removeToken();

        assertThat(credentials.get(ManageGitHubAccount.TOKEN)).isEmpty();
        assertThat(model.status().get()).isEqualTo("The token was removed from the vault");
        assertThat(model.hasToken().get()).isFalse();
    }
}
