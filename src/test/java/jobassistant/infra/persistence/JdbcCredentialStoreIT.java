package jobassistant.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Clock;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Credentials are kept in the vault's {@code credential} table (SRS-85). */
@Tag("integration")
@Tag("SRS-85")
@DisplayName("Credential store")
class JdbcCredentialStoreIT {

    @TempDir
    Path folder;

    private H2Vault vault;
    private JdbcTransactions transactions;
    private JdbcCredentialStore store;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        store = new JdbcCredentialStore(transactions, Clock.systemUTC());
    }

    @AfterEach
    void close() {
        vault.close();
    }

    @Test
    @DisplayName("a saved secret is read back, replaced, and deleted")
    void roundTrip() {
        assertThat(transactions.inTransaction(() -> store.get("github.token"))).isEmpty();

        transactions.run(() -> store.save("github.token", "first"));
        transactions.run(() -> store.save("github.token", "second"));
        assertThat(transactions.inTransaction(() -> store.get("github.token"))).hasValue("second");

        transactions.run(() -> store.delete("github.token"));
        assertThat(transactions.inTransaction(() -> store.get("github.token"))).isEmpty();
    }
}
