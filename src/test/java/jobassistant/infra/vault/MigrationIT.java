package jobassistant.infra.vault;

import static jobassistant.infra.vault.TestVaults.columnExists;
import static jobassistant.infra.vault.TestVaults.evidenceTexts;
import static jobassistant.infra.vault.TestVaults.failingSettings;
import static jobassistant.infra.vault.TestVaults.folderWithBackup;
import static jobassistant.infra.vault.TestVaults.insertEvidence;
import static jobassistant.infra.vault.TestVaults.newerSettings;
import static jobassistant.infra.vault.TestVaults.passphrase;
import static jobassistant.infra.vault.TestVaults.settings;
import static jobassistant.infra.vault.TestVaults.tableExists;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * TDD.md section 7. BDD.md section 2, the migration scenarios. The "newer application" adds
 * test migrations V9001 from {@code src/test/resources/db/migration-test}.
 */
@Tag("integration")
@Tag("SRS-80")
@DisplayName("Schema migration")
class MigrationIT {

    @TempDir
    Path root;

    private Path folder;

    @BeforeEach
    void olderVault() {
        folder = root.resolve("data");
        try (H2Vault vault = H2Vault.create(folder, passphrase(), settings())) {
            insertEvidence(vault.dataSource(), "Spring Boot");
        }
    }

    @Nested
    @DisplayName("Scenario: schema migration backs up the database first")
    class Upgrade {

        @Test
        @DisplayName("the upgrade is applied and existing records are still present")
        void upgradeKeepsRecords() {
            try (H2Vault vault = H2Vault.open(folder, passphrase(), newerSettings())) {
                assertThat(vault.schemaVersion()).isEqualTo("9001");
                assertThat(columnExists(vault.dataSource(), "evidence_item", "test_note")).isTrue();
                assertThat(evidenceTexts(vault.dataSource())).containsExactly("Spring Boot");
            }
        }

        @Test
        @DisplayName("a copy of the database from before the migration is kept in the data folder")
        void backupIsTakenBeforeMigration() {
            Path backup;
            try (H2Vault vault = H2Vault.open(folder, passphrase(), newerSettings())) {
                backup = vault.migrationBackup().orElseThrow();
            }

            assertThat(backup).startsWith(folder).isRegularFile();
            try (H2Vault old = H2Vault.open(
                    folderWithBackup(folder, backup, root.resolve("restored")), passphrase(), settings())) {
                assertThat(old.schemaVersion()).isEqualTo(TestVaults.CURRENT_VERSION);
                assertThat(columnExists(old.dataSource(), "evidence_item", "test_note")).isFalse();
                assertThat(evidenceTexts(old.dataSource())).containsExactly("Spring Boot");
            }
        }

        @Test
        @DisplayName("no backup is made when there is nothing to migrate")
        void noBackupWithoutMigration() {
            try (H2Vault vault = H2Vault.open(folder, passphrase(), settings())) {
                assertThat(vault.migrationBackup()).isEmpty();
            }

            assertThat(folder.resolve(H2Vault.BACKUP_FOLDER)).doesNotExist();
        }
    }

    @Nested
    @DisplayName("Scenario: a failed migration leaves the backup usable")
    class FailedUpgrade {

        @Test
        @DisplayName("the failure names the backup, and the backup opens with the older version")
        void failureNamesUsableBackup() {
            VaultUpgradeFailedException failure = catchThrowableOfType(VaultUpgradeFailedException.class,
                    () -> H2Vault.open(folder, passphrase(), failingSettings()));

            assertThat(failure).isNotNull();
            assertThat(failure.backup()).isRegularFile();
            assertThat(failure.getMessage()).contains(failure.backup().toString());
            try (H2Vault old = H2Vault.open(
                    folderWithBackup(folder, failure.backup(), root.resolve("restored")), passphrase(), settings())) {
                assertThat(evidenceTexts(old.dataSource())).containsExactly("Spring Boot");
            }
        }

        @Test
        @DisplayName("the vault itself is put back as it was before the failed migration")
        void vaultIsRestored() {
            catchThrowableOfType(VaultUpgradeFailedException.class,
                    () -> H2Vault.open(folder, passphrase(), failingSettings()));

            try (H2Vault vault = H2Vault.open(folder, passphrase(), settings())) {
                assertThat(vault.schemaVersion()).isEqualTo(TestVaults.CURRENT_VERSION);
                assertThat(tableExists(vault.dataSource(), "half_done")).isFalse();
                assertThat(evidenceTexts(vault.dataSource())).containsExactly("Spring Boot");
            }
        }

        @Test
        @DisplayName("the backup is kept after the vault is restored")
        void backupIsKept() throws Exception {
            VaultUpgradeFailedException failure = catchThrowableOfType(VaultUpgradeFailedException.class,
                    () -> H2Vault.open(folder, passphrase(), failingSettings()));

            assertThat(failure.backup()).exists();
            try (var backups = Files.list(folder.resolve(H2Vault.BACKUP_FOLDER))) {
                assertThat(backups).hasSize(1);
            }
        }
    }
}
