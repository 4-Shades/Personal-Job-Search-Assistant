package jobassistant.infra.vault;

import static jobassistant.infra.vault.TestVaults.filesContaining;
import static jobassistant.infra.vault.TestVaults.passphrase;
import static jobassistant.infra.vault.TestVaults.settings;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Optional;
import jobassistant.app.github.ManageGitHubAccount;
import jobassistant.app.port.GitHubAccount;
import jobassistant.app.port.VaultSession;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.testfixtures.GitHubFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** BDD.md section 12: credentials are stored only in the vault (SRS-85). */
@Tag("integration")
@Tag("SRS-85")
@DisplayName("Credential storage")
class CredentialStorageIT {

    @Test
    @DisplayName("Scenario: a saved GitHub token is in the encrypted vault and in no file outside it")
    void tokenOnlyInVault(@TempDir Path data, @TempDir Path config) {
        new PropertiesAppConfigStore(config).saveDataFolder(data);
        H2Vaults vaults = new H2Vaults(settings());
        try (VaultSession session = vaults.create(data, passphrase())) {
            new ManageGitHubAccount(session.transactions(), session.credentials())
                    .save(GitHubFixtures.USER, GitHubFixtures.TOKEN);
        }

        assertThat(filesContaining(data, GitHubFixtures.TOKEN)).isEmpty();
        assertThat(filesContaining(config, GitHubFixtures.TOKEN)).isEmpty();
        try (VaultSession session = vaults.open(data, passphrase())) {
            assertThat(new ManageGitHubAccount(session.transactions(), session.credentials()).account())
                    .hasValue(new GitHubAccount(GitHubFixtures.USER, Optional.of(GitHubFixtures.TOKEN)));
        }
    }
}
