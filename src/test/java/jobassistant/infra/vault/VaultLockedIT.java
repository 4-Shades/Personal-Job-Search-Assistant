package jobassistant.infra.vault;

import static jobassistant.infra.vault.TestVaults.passphrase;
import static jobassistant.infra.vault.TestVaults.settings;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import jobassistant.app.port.VaultSession;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Work still running in the background must not open the vault again after it was locked. */
@Tag("integration")
@Tag("SRS-58")
@Tag("V11")
@DisplayName("A locked vault")
class VaultLockedIT {

    @TempDir
    Path folder;

    @Test
    @DisplayName("gives no more connections, and its file stays closed")
    void staysLocked() throws Exception {
        VaultSession session = new H2Vaults(settings()).create(folder, passphrase());
        session.close();
        byte[] before = Files.readAllBytes(folder.resolve(H2Vault.DATABASE_FILE));

        assertThatThrownBy(() -> session.transactions().inTransaction(session.jobs()::findAll))
                .hasRootCauseInstanceOf(SQLException.class).hasRootCauseMessage("The vault is locked");

        assertThat(Files.readAllBytes(folder.resolve(H2Vault.DATABASE_FILE))).isEqualTo(before);
        new H2Vaults(settings()).open(folder, passphrase()).close();
    }
}
