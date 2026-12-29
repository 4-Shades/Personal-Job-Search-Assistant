package jobassistant.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;
import jobassistant.domain.source.SourceKind;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The source list survives in the vault with its permission and interval (SRS-14, migration V7). */
@Tag("integration")
@Tag("SRS-14")
@DisplayName("Source repository")
class JdbcSourceRepositoryIT {

    @TempDir
    Path folder;

    private H2Vault vault;
    private JdbcTransactions transactions;
    private JdbcSourceRepository repository;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        repository = new JdbcSourceRepository(transactions);
    }

    @AfterEach
    void close() {
        vault.close();
    }

    private static JobSourceEntry entry(String name, SourceKind kind, boolean permitted) {
        return new JobSourceEntry(SourceId.random(), name, kind, URI.create("https://feeds.example.com/" + name.length()),
                permitted, Duration.ofSeconds(7));
    }

    @Test
    @DisplayName("sources round-trip in the order added, and saving again updates")
    void roundTrip() {
        JobSourceEntry rss = entry("Example RSS", SourceKind.RSS, true);
        JobSourceEntry careers = entry("Acme Careers", SourceKind.CAREER_PAGE, false);
        transactions.run(() -> {
            repository.save(rss);
            repository.save(careers);
            repository.save(rss.withPermitted(false));
        });

        assertThat(transactions.inTransaction(repository::findAll)).containsExactly(rss.withPermitted(false), careers);
        assertThat(transactions.inTransaction(() -> repository.findById(careers.id()))).hasValue(careers);

        transactions.run(() -> repository.delete(rss.id()));
        assertThat(transactions.inTransaction(repository::findAll)).containsExactly(careers);
    }

    @Test
    @DisplayName("the vault refuses a second source with the same name in another case")
    void uniqueName() {
        transactions.run(() -> repository.save(entry("Example RSS", SourceKind.RSS, true)));

        assertThatThrownBy(() -> transactions.run(() -> repository.save(entry("EXAMPLE rss", SourceKind.RSS, true))))
                .isInstanceOf(PersistenceException.class);
    }
}
