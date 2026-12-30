package jobassistant.app.setup;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.InMemoryAppConfigStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 2: the unlock passphrase (SRS-58). */
@Tag("usecase")
@Tag("SRS-58")
@DisplayName("Unlock")
class UnlockTest {

    private static final Path FOLDER = Path.of("data");

    private final FakeVaults vaults = new FakeVaults();
    private final InMemoryAppConfigStore config = new InMemoryAppConfigStore();
    private final Unlock unlock = new Unlock(vaults, config);

    @Test
    @Tag("SRS-57")
    @DisplayName("on first run, setup is needed")
    void firstRunNeedsSetup() {
        assertThat(unlock.start()).isEqualTo(new StartState.NeedsSetup(null));
    }

    @Test
    @DisplayName("with a remembered vault, the passphrase is asked for")
    void rememberedVaultNeedsUnlock() {
        vaults.existing(FOLDER, "correct horse");
        config.saveDataFolder(FOLDER);

        assertThat(unlock.start()).isEqualTo(new StartState.NeedsUnlock(FOLDER));
    }

    @Test
    @DisplayName("a remembered folder that no longer holds a vault leads to setup, with a notice")
    void missingVaultNeedsSetupWithNotice() {
        config.saveDataFolder(FOLDER);

        assertThat(unlock.start()).isEqualTo(new StartState.NeedsSetup(
                "No vault was found in " + FOLDER + ". Set up a new vault, or choose the folder that holds yours."));
    }

    @Test
    @DisplayName("Scenario: the correct passphrase unlocks the vault")
    void correctPassphraseUnlocks() {
        vaults.existing(FOLDER, "correct horse");
        config.saveDataFolder(FOLDER);

        UnlockResult result = unlock.unlock("correct horse".toCharArray());

        assertThat(result).isInstanceOf(UnlockResult.Unlocked.class);
        assertThat(((UnlockResult.Unlocked) result).session().dataFolder()).isEqualTo(FOLDER);
    }

    @Test
    @Tag("SRS-63")
    @DisplayName("a vault that is open elsewhere is not opened a second time")
    void inUse() {
        vaults.existing(FOLDER, "correct horse");
        config.saveDataFolder(FOLDER);
        vaults.openElsewhere(FOLDER);

        assertThat(unlock.unlock("correct horse".toCharArray())).isEqualTo(new UnlockResult.InUse());
    }

    @Test
    @DisplayName("Scenario: a wrong passphrase is refused")
    void wrongPassphraseIsRefused() {
        vaults.existing(FOLDER, "correct horse");
        config.saveDataFolder(FOLDER);

        assertThat(unlock.unlock("wrong horse".toCharArray())).isEqualTo(new UnlockResult.WrongPassphrase());
        assertThat(unlock.unlock(new char[0])).isEqualTo(new UnlockResult.WrongPassphrase());
    }

    @Test
    @Tag("SRS-80")
    @DisplayName("a failed upgrade says where the backup is")
    void upgradeFailureNamesBackup() {
        vaults.existing(FOLDER, "correct horse");
        vaults.failUpgrade(Path.of("data", "backups", "vault-v1.mv.db"));
        config.saveDataFolder(FOLDER);

        UnlockResult result = unlock.unlock("correct horse".toCharArray());

        assertThat(result).isInstanceOfSatisfying(UnlockResult.UpgradeFailed.class,
                failed -> assertThat(failed.backup()).isEqualTo(Path.of("data", "backups", "vault-v1.mv.db")));
    }
}
