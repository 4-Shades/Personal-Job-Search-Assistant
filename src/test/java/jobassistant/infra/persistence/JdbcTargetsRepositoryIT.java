package jobassistant.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.profile.JobTargets;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Job targets survive a save and load unchanged (SRS-30). */
@Tag("integration")
@Tag("SRS-30")
@DisplayName("Targets repository")
class JdbcTargetsRepositoryIT {

    @TempDir
    Path folder;

    private H2Vault vault;
    private JdbcTransactions transactions;
    private JdbcTargetsRepository repository;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        repository = new JdbcTargetsRepository(transactions);
    }

    @AfterEach
    void close() {
        vault.close();
    }

    private JobTargets load() {
        return transactions.inTransaction(repository::load);
    }

    @Test
    @DisplayName("a new vault has no targets")
    void emptyAtFirst() {
        assertThat(load()).isEqualTo(JobTargets.none());
    }

    @Test
    @DisplayName("roles and locations keep their order, and arrangements round-trip")
    void roundTrip() {
        JobTargets targets = new JobTargets(List.of("Java Developer", "Backend Engineer"),
                List.of("Manila", "Cebu"), Set.of(WorkArrangement.HYBRID, WorkArrangement.REMOTE));

        transactions.run(() -> repository.save(targets));

        assertThat(load()).isEqualTo(targets);
        assertThat(load().roles()).containsExactly("Java Developer", "Backend Engineer");
    }

    @Test
    @DisplayName("saving again replaces the earlier targets")
    void replaces() {
        transactions.run(() -> repository.save(new JobTargets(List.of("Java Developer"), List.of("Manila"),
                Set.of(WorkArrangement.ONSITE))));
        JobTargets later = new JobTargets(List.of("Data Engineer"), List.of(), Set.of());

        transactions.run(() -> repository.save(later));

        assertThat(load()).isEqualTo(later);
    }
}
