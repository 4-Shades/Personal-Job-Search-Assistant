package jobassistant.infra.vault;

import static jobassistant.infra.vault.TestVaults.filesContaining;
import static jobassistant.infra.vault.TestVaults.insertEvidence;
import static jobassistant.infra.vault.TestVaults.passphrase;
import static jobassistant.infra.vault.TestVaults.settings;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * BDD.md section 2, "The database file holds no readable resume text". Import arrives in
 * phase 13, so the phrase is written as an evidence row. A control run on an unencrypted H2
 * database shows that the scan finds the phrase when it is there.
 */
@Tag("integration")
@Tag("SRS-79")
@Tag("V11")
@DisplayName("Plaintext scan")
class PlaintextScanIT {

    private static final String PHRASE = "Kotlin Multiplatform";

    @Test
    @DisplayName("no file in the data folder contains a saved phrase after the vault is closed")
    void noReadableText(@TempDir Path folder) {
        try (H2Vault vault = H2Vault.create(folder, passphrase(), settings())) {
            insertEvidence(vault.dataSource(), "Built an app with " + PHRASE);
        }

        assertThat(filesContaining(folder, PHRASE)).isEmpty();
    }

    @Test
    @DisplayName("control: the same scan finds the phrase in an unencrypted H2 database")
    void scanFindsPlaintext(@TempDir Path folder) throws Exception {
        String url = "jdbc:h2:file:" + folder.resolve("plain").toAbsolutePath() + ";TRACE_LEVEL_FILE=0";
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE TABLE note (text VARCHAR(200))");
            }
            try (PreparedStatement insert = connection.prepareStatement("INSERT INTO note VALUES (?)")) {
                insert.setString(1, "Built an app with " + PHRASE);
                insert.executeUpdate();
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute("SHUTDOWN");
            }
        }

        assertThat(filesContaining(folder, PHRASE)).isNotEmpty();
    }
}
