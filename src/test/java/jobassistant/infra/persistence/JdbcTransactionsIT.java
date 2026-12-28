package jobassistant.infra.persistence;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Clock;
import jobassistant.domain.job.Job;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** One transaction per use case, so a record and its links are saved together (SRS-89). */
@Tag("integration")
@Tag("SRS-89")
@DisplayName("JDBC transactions")
class JdbcTransactionsIT {

    @TempDir
    Path folder;

    private H2Vault vault;
    private JdbcTransactions transactions;
    private JdbcJobRepository jobs;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        jobs = new JdbcJobRepository(transactions);
    }

    @AfterEach
    void close() {
        vault.close();
    }

    private long jobCount() {
        return transactions.inTransaction(() -> (long) jobs.findAll().size());
    }

    @Test
    @DisplayName("work is committed when the transaction ends normally, and its result is returned")
    void commits() {
        Job job = aJob().build();

        Job returned = transactions.inTransaction(() -> {
            jobs.save(job);
            return job;
        });

        assertThat(returned).isSameAs(job);
        assertThat(jobCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("nothing is saved when the work fails part way")
    void rollsBackOnFailure() {
        assertThatThrownBy(() -> transactions.run(() -> {
            jobs.save(aJob().build());
            throw new IllegalStateException("failed after the first save");
        })).hasMessage("failed after the first save");

        assertThat(jobCount()).isZero();
    }

    @Test
    @DisplayName("an inner transaction joins the outer one")
    void innerJoinsOuter() {
        assertThatThrownBy(() -> transactions.run(() -> {
            transactions.run(() -> jobs.save(aJob().build()));
            throw new IllegalStateException("outer failed");
        })).hasMessage("outer failed");

        assertThat(jobCount()).isZero();
    }

    @Test
    @DisplayName("a failure in an inner transaction rolls back the whole one, even if the outer work catches it")
    void innerFailureRollsBackAll() {
        assertThatThrownBy(() -> transactions.run(() -> {
            jobs.save(aJob().build());
            try {
                transactions.run(() -> {
                    throw new IllegalStateException("inner failed");
                });
            } catch (IllegalStateException expected) {
                // The outer work carries on, but the transaction must not commit.
            }
        })).isInstanceOf(PersistenceException.class)
                .hasMessage("The transaction was rolled back because part of it failed");

        assertThat(jobCount()).isZero();
    }

    @Test
    @DisplayName("a repository used outside a transaction is refused")
    void repositoryNeedsTransaction() {
        assertThatThrownBy(() -> jobs.findAll())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Repositories must be used inside Transactions.inTransaction");
    }

    @Test
    @DisplayName("each repository can use its own clock")
    void clockIsInjected() {
        assertThat(new JdbcEvidenceRepository(transactions, Clock.systemUTC())).isNotNull();
    }
}
