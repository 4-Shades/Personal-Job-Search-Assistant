package jobassistant.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Ollama address and model are kept in the vault (SRS-2). */
@Tag("integration")
@Tag("SRS-2")
@DisplayName("Settings repository")
class JdbcSettingsRepositoryIT {

    @TempDir
    Path folder;

    @Test
    @DisplayName("a new vault has the default address and model, and a saved endpoint survives a restart")
    void roundTrip() {
        OllamaEndpoint other = OllamaEndpoint.parse("http://127.0.0.1:11500", "qwen2.5:3b");
        try (H2Vault vault = VaultFixture.create(folder)) {
            JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
            JdbcSettingsRepository settings = new JdbcSettingsRepository(transactions);

            assertThat(transactions.inTransaction(settings::ollamaEndpoint)).isEqualTo(OllamaEndpoint.defaults());
            transactions.run(() -> settings.saveOllamaEndpoint(other));
        }

        try (H2Vault vault = VaultFixture.open(folder)) {
            JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
            assertThat(transactions.inTransaction(new JdbcSettingsRepository(transactions)::ollamaEndpoint))
                    .isEqualTo(other);
        }
    }
}
