package jobassistant.infra.vault;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import jobassistant.app.port.PassphraseRejectedException;
import jobassistant.app.port.UpgradeFailedException;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.evidence.EvidenceItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The {@code Vaults} port over the encrypted H2 vault, as the setup and unlock use cases see it. */
@Tag("integration")
@Tag("SRS-58")
@DisplayName("H2 vaults")
class H2VaultsIT {

    @TempDir
    Path folder;

    private final H2Vaults vaults = new H2Vaults(TestVaults.settings());

    @Test
    @DisplayName("a created vault gives a session whose repositories save inside its transactions")
    void sessionWorks() {
        EvidenceItem item = anEvidence().verified().skill("Docker").build();
        try (VaultSession session = vaults.create(folder, TestVaults.passphrase())) {
            session.transactions().run(() -> session.evidence().save(item));
        }

        assertThat(vaults.exists(folder)).isTrue();
        try (VaultSession session = vaults.open(folder, TestVaults.passphrase())) {
            assertThat(session.dataFolder()).isEqualTo(folder);
            assertThat(session.transactions().inTransaction(session.evidence()::findAll)).containsExactly(item);
        }
    }

    @Test
    @DisplayName("a wrong passphrase is reported as the application's own exception")
    void wrongPassphrase() {
        vaults.create(folder, TestVaults.passphrase()).close();

        assertThatThrownBy(() -> vaults.open(folder, TestVaults.wrongPassphrase()))
                .isInstanceOf(PassphraseRejectedException.class);
    }

    @Test
    @Tag("SRS-80")
    @DisplayName("a failed upgrade is reported with the backup")
    void upgradeFailure() {
        vaults.create(folder, TestVaults.passphrase()).close();

        assertThatThrownBy(() -> new H2Vaults(TestVaults.failingSettings()).open(folder, TestVaults.passphrase()))
                .isInstanceOfSatisfying(UpgradeFailedException.class,
                        e -> assertThat(e.backup()).isRegularFile());
    }
}
