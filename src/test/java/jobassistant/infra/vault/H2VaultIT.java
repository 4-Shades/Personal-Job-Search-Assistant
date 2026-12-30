package jobassistant.infra.vault;

import static jobassistant.infra.vault.TestVaults.evidenceTexts;
import static jobassistant.infra.vault.TestVaults.insertEvidence;
import static jobassistant.infra.vault.TestVaults.passphrase;
import static jobassistant.infra.vault.TestVaults.settings;
import static jobassistant.infra.vault.TestVaults.snapshot;
import static jobassistant.infra.vault.TestVaults.wrongPassphrase;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** TDD.md section 7. BDD.md section 2, the passphrase scenarios. */
@Tag("integration")
@Tag("SRS-58")
@Tag("V11")
@DisplayName("H2 vault")
class H2VaultIT {

    @TempDir
    Path folder;

    @Nested
    @DisplayName("Scenario: the correct passphrase unlocks the vault")
    class CorrectPassphrase {

        @Test
        @DisplayName("a vault reopened with the correct passphrase holds what was saved")
        void reopensWithCorrectPassphrase() {
            try (H2Vault vault = H2Vault.create(folder, passphrase(), settings())) {
                insertEvidence(vault.dataSource(), "Spring Boot");
            }

            try (H2Vault vault = H2Vault.open(folder, passphrase(), settings())) {
                assertThat(evidenceTexts(vault.dataSource())).containsExactly("Spring Boot");
            }
        }

        @Test
        @DisplayName("a new vault is at the current schema version and made no backup")
        void newVaultIsCurrent() {
            try (H2Vault vault = H2Vault.create(folder, passphrase(), settings())) {
                assertThat(vault.schemaVersion()).isEqualTo(TestVaults.CURRENT_VERSION);
                assertThat(vault.migrationBackup()).isEmpty();
            }
        }

        @Test
        @DisplayName("the vault reports whether a data folder holds a vault")
        void exists() {
            assertThat(H2Vault.exists(folder)).isFalse();
            H2Vault.create(folder, passphrase(), settings()).close();
            assertThat(H2Vault.exists(folder)).isTrue();
        }
    }

    @Nested
    @DisplayName("Scenario: a wrong passphrase is refused")
    class WrongPassphrase {

        @Test
        @DisplayName("a wrong passphrase is refused and leaves every file in the data folder unchanged")
        void wrongPassphraseIsRefused() {
            try (H2Vault vault = H2Vault.create(folder, passphrase(), settings())) {
                insertEvidence(vault.dataSource(), "Spring Boot");
            }
            Map<String, String> before = snapshot(folder);

            assertThatThrownBy(() -> H2Vault.open(folder, wrongPassphrase(), settings()))
                    .isInstanceOf(WrongPassphraseException.class)
                    .hasMessage("The passphrase is wrong");

            assertThat(snapshot(folder)).isEqualTo(before);
        }
    }

    @Nested
    @DisplayName("Data folder")
    class DataFolder {

        @Test
        @Tag("SRS-79")
        @DisplayName("the vault keeps only its database, its header and an empty lock file in the data folder")
        void onlyVaultFiles() {
            try (H2Vault vault = H2Vault.create(folder, passphrase(), settings())) {
                insertEvidence(vault.dataSource(), "Spring Boot");
            }

            assertThat(snapshot(folder).keySet())
                    .containsExactlyInAnyOrder(H2Vault.DATABASE_FILE, H2Vault.HEADER_FILE, VaultLock.FILE);
            assertThat(folder.resolve(VaultLock.FILE)).isEmptyFile();
        }

        @Test
        @DisplayName("creating a vault where one exists is refused")
        void createRefusesExistingVault() {
            H2Vault.create(folder, passphrase(), settings()).close();

            assertThatThrownBy(() -> H2Vault.create(folder, passphrase(), settings()))
                    .isInstanceOf(VaultException.class)
                    .hasMessageStartingWith("A vault already exists in");
        }

        @Test
        @DisplayName("opening a folder with no vault is refused and creates nothing")
        void openRefusesMissingVault() throws Exception {
            assertThatThrownBy(() -> H2Vault.open(folder, passphrase(), settings()))
                    .isInstanceOf(VaultNotFoundException.class);

            try (var files = Files.list(folder)) {
                assertThat(files).isEmpty();
            }
        }

        @Test
        @DisplayName("the header holds the salt and iteration count, not the passphrase")
        void headerHoldsNoSecret() throws Exception {
            H2Vault.create(folder, passphrase(), settings()).close();

            String header = Files.readString(folder.resolve(H2Vault.HEADER_FILE));

            assertThat(header).contains("kdf=PBKDF2WithHmacSHA256", "iterations=1000", "salt=")
                    .doesNotContain("correct", "horse");
        }
    }
}
