package jobassistant.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import jobassistant.app.port.DocumentContent;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Imported files are kept inside the encrypted vault (SRS-79). */
@Tag("integration")
@Tag("SRS-79")
@DisplayName("Document store")
class JdbcDocumentStoreIT {

    private static final DocumentContent RESUME = new DocumentContent("resume.pdf", "application/pdf",
            "%PDF resume bytes".getBytes(StandardCharsets.US_ASCII), "SKILLS\nJava");

    @TempDir
    Path folder;

    private H2Vault vault;
    private JdbcTransactions transactions;
    private JdbcDocumentStore store;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        store = new JdbcDocumentStore(transactions, Clock.fixed(Instant.parse("2026-12-29T00:00:00Z"), ZoneOffset.UTC));
    }

    @AfterEach
    void close() {
        vault.close();
    }

    @Test
    @DisplayName("stores the file's bytes, name and type")
    void stores() throws Exception {
        assertThat(transactions.inTransaction(() -> store.storeIfNew(RESUME))).isTrue();

        assertThat(transactions.inTransaction(store::fileNames)).containsExactly("resume.pdf");
        try (var connection = vault.dataSource().getConnection();
                PreparedStatement select = connection.prepareStatement(
                        "SELECT media_type, content, sha256 FROM imported_document");
                ResultSet row = select.executeQuery()) {
            assertThat(row.next()).isTrue();
            assertThat(row.getString("media_type")).isEqualTo("application/pdf");
            assertThat(row.getBytes("content")).isEqualTo(RESUME.bytes());
            assertThat(row.getString("sha256")).hasSize(64);
        }
    }

    @Test
    @DisplayName("the same bytes are stored once, even under another name")
    void storedOnce() {
        transactions.run(() -> store.storeIfNew(RESUME));
        DocumentContent renamed = new DocumentContent("copy.pdf", RESUME.mediaType(), RESUME.bytes(), RESUME.text());

        assertThat(transactions.inTransaction(() -> store.storeIfNew(renamed))).isFalse();
        assertThat(transactions.inTransaction(store::fileNames)).containsExactly("resume.pdf");
    }
}
