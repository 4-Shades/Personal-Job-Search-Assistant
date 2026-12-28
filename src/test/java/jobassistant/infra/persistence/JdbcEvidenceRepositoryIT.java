package jobassistant.infra.persistence;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.UserEditFixture;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Evidence items survive a save and load unchanged (SRS-8, SRS-9). */
@Tag("integration")
@Tag("SRS-8")
@Tag("SRS-9")
@DisplayName("Evidence repository")
class JdbcEvidenceRepositoryIT {

    private static final Instant MONDAY = Instant.parse("2026-12-21T09:00:00Z");
    private static final Instant TUESDAY = Instant.parse("2026-12-22T09:00:00Z");

    @TempDir
    Path folder;

    private H2Vault vault;
    private JdbcTransactions transactions;
    private final AtomicReference<Instant> now = new AtomicReference<>(MONDAY);
    private JdbcEvidenceRepository repository;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        Clock clock = new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        repository = new JdbcEvidenceRepository(transactions, clock);
    }

    @AfterEach
    void close() {
        vault.close();
    }

    private void save(EvidenceItem item) {
        transactions.run(() -> repository.save(item));
    }

    private EvidenceItem load(EvidenceItem item) {
        return transactions.inTransaction(() -> repository.findById(item.id())).orElseThrow();
    }

    @Test
    @DisplayName("an item derived from a document is loaded with its type, text, source and status")
    void derivedRoundTrip() {
        EvidenceItem item = anEvidence().inferred().skill("Spring Boot").fromDocument("resume.pdf").build();

        save(item);

        assertThat(load(item)).isEqualTo(item);
    }

    @Test
    @DisplayName("items entered by the user and from a repository round-trip too")
    void otherSourcesRoundTrip() {
        EvidenceItem entered = anEvidence().verified().project("Built a REST API").build();
        EvidenceItem fromRepository = anEvidence().inferred().project("Inventory API").fromRepository("alpha").build();

        save(entered);
        save(fromRepository);

        assertThat(load(entered)).isEqualTo(entered);
        assertThat(load(fromRepository)).isEqualTo(fromRepository);
        assertThat(transactions.inTransaction(repository::findAll))
                .containsExactlyInAnyOrder(entered, fromRepository);
    }

    @Test
    @Tag("SRS-10")
    @DisplayName("saving a confirmed item updates its status and keeps its creation time")
    void confirmUpdates() throws SQLException {
        EvidenceItem inferred = anEvidence().inferred().skill("Docker").build();
        save(inferred);
        now.set(TUESDAY);

        save(inferred.confirm(UserEditFixture.token()));

        assertThat(load(inferred).status()).isEqualTo(EvidenceStatus.VERIFIED);
        assertThat(timestamps(inferred)).containsExactly(MONDAY, TUESDAY);
    }

    @Test
    @DisplayName("an edited text replaces the old one")
    void editReplacesText() {
        EvidenceItem item = anEvidence().verified().skill("Postgres").build();
        save(item);

        save(item.withText("PostgreSQL 15", UserEditFixture.token()));

        assertThat(load(item).text()).isEqualTo("PostgreSQL 15");
    }

    @Test
    @DisplayName("a deleted item is gone")
    void deleteRemoves() {
        EvidenceItem item = anEvidence().verified().skill("COBOL").build();
        save(item);

        transactions.run(() -> repository.delete(item.id()));

        assertThat(transactions.inTransaction(() -> repository.findById(item.id()))).isEmpty();
    }

    private java.util.List<Instant> timestamps(EvidenceItem item) throws SQLException {
        try (Connection connection = vault.dataSource().getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT created_at, updated_at FROM evidence_item WHERE id = ?")) {
            statement.setObject(1, item.id().value());
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return java.util.List.of(
                        rows.getObject(1, OffsetDateTime.class).toInstant(),
                        rows.getObject(2, OffsetDateTime.class).toInstant());
            }
        }
    }
}
