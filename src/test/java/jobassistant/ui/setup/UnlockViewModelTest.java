package jobassistant.ui.setup;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.Unlock;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.InMemoryAppConfigStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 2: the unlock screen's logic (SRS-58). */
@Tag("unit")
@Tag("SRS-58")
@DisplayName("Unlock view model")
class UnlockViewModelTest {

    private static final Path FOLDER = Path.of("data");

    private final FakeVaults vaults = new FakeVaults().existing(FOLDER, "correct horse");
    private final InMemoryAppConfigStore config = new InMemoryAppConfigStore();
    private UnlockViewModel model;
    private final AtomicReference<VaultSession> unlocked = new AtomicReference<>();

    @BeforeEach
    void create() {
        config.saveDataFolder(FOLDER);
        model = new UnlockViewModel(new Unlock(vaults, config), Runnable::run, Runnable::run, FOLDER);
    }

    @Test
    @DisplayName("names the data folder being unlocked")
    void namesFolder() {
        assertThat(model.folderText()).isEqualTo("Vault in " + FOLDER);
    }

    @Test
    @DisplayName("Scenario: the correct passphrase unlocks the vault")
    void unlocks() {
        model.unlock("correct horse".toCharArray(), unlocked::set, () -> { });

        assertThat(unlocked.get()).isNotNull();
        assertThat(model.error().get()).isEmpty();
    }

    @Test
    @DisplayName("Scenario: a wrong passphrase is refused and no data is shown")
    void wrongPassphrase() {
        model.unlock("wrong horse".toCharArray(), unlocked::set, () -> { });

        assertThat(unlocked.get()).isNull();
        assertThat(model.error().get()).isEqualTo("The passphrase is wrong");
        assertThat(model.busy().get()).isFalse();
    }

    @Test
    @Tag("SRS-80")
    @DisplayName("a failed upgrade says where the backup is")
    void upgradeFailed() {
        vaults.failUpgrade(Path.of("data", "backups", "vault-v1.mv.db"));

        model.unlock("correct horse".toCharArray(), unlocked::set, () -> { });

        assertThat(model.error().get()).contains(Path.of("data", "backups", "vault-v1.mv.db").toString());
    }
}
