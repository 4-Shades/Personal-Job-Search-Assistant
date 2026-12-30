package jobassistant.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.domain.match.Weights;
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
    @Tag("SRS-29")
    @DisplayName("a new vault has the default weights, and saved weights survive a restart")
    void weights() {
        Weights chosen = Weights.of(0.1, 0.2, 0.3, 0.15, 0.25);
        try (H2Vault vault = VaultFixture.create(folder)) {
            JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
            JdbcSettingsRepository settings = new JdbcSettingsRepository(transactions);

            assertThat(transactions.inTransaction(settings::weights)).isEqualTo(Weights.defaults());
            transactions.run(() -> settings.saveWeights(chosen));
        }

        try (H2Vault vault = VaultFixture.open(folder)) {
            JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
            assertThat(transactions.inTransaction(new JdbcSettingsRepository(transactions)::weights))
                    .isEqualTo(chosen);
        }
    }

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

    @Test
    @Tag("SRS-6")
    @Tag("SRS-61")
    @DisplayName("tray mode and email are off in a new vault, and saved choices come back")
    void notifications() {
        MailSettings mail = new MailSettings(true, "smtp.example.com", 465, MailSettings.Security.TLS,
                "alex@example.com", "alex");
        try (H2Vault vault = VaultFixture.create(folder)) {
            JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
            JdbcSettingsRepository settings = new JdbcSettingsRepository(transactions);
            assertThat(transactions.inTransaction(settings::trayMode)).isFalse();
            assertThat(transactions.inTransaction(settings::mail)).isEmpty();

            transactions.run(() -> {
                settings.saveTrayMode(true);
                settings.saveMail(mail);
            });

            assertThat(transactions.inTransaction(settings::trayMode)).isTrue();
            assertThat(transactions.inTransaction(settings::mail)).hasValue(mail);
        }
    }
}
