package jobassistant.infra.persistence;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Optional;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobPair;
import jobassistant.domain.job.MergedIdentity;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** "Not a duplicate" decisions and merged identities survive in the vault (SRS-18, SRS-19). */
@Tag("integration")
@Tag("SRS-19")
@DisplayName("Duplicate reviews in the vault")
class JdbcDuplicateReviewsIT {

    @TempDir
    Path folder;

    private H2Vault vault;
    private JdbcTransactions transactions;
    private JdbcJobRepository jobs;
    private JdbcDuplicateReviews reviews;
    private Job first;
    private Job second;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        jobs = new JdbcJobRepository(transactions);
        reviews = new JdbcDuplicateReviews(transactions);
        first = aJob().title("Java Developer").build();
        second = aJob().title("Java Developer").build();
        transactions.run(() -> {
            jobs.save(first);
            jobs.save(second);
        });
    }

    @AfterEach
    void close() {
        vault.close();
    }

    @Test
    @DisplayName("a pair marked \"Not a duplicate\" is stored once, whichever way round it is marked")
    void notDuplicate() {
        transactions.run(() -> {
            reviews.markNotDuplicate(JobPair.of(first.id(), second.id()));
            reviews.markNotDuplicate(JobPair.of(second.id(), first.id()));
        });

        assertThat(transactions.inTransaction(reviews::notDuplicates))
                .containsExactly(JobPair.of(first.id(), second.id()));
    }

    @Test
    @Tag("SRS-18")
    @DisplayName("merged identities are stored with and without a source identifier or URL")
    void mergedIdentities() {
        MergedIdentity withId = new MergedIdentity(first.id(), "Example RSS", Optional.of("rss-9"),
                Optional.of("https://b.example/9"));
        MergedIdentity bare = new MergedIdentity(first.id(), "Manual", Optional.empty(), Optional.empty());

        transactions.run(() -> {
            reviews.recordMerged(withId);
            reviews.recordMerged(bare);
        });

        assertThat(transactions.inTransaction(reviews::mergedIdentities)).containsExactlyInAnyOrder(withId, bare);
    }

    @Test
    @DisplayName("deleting a job removes its decisions and merged identities")
    void cascade() {
        transactions.run(() -> {
            reviews.markNotDuplicate(JobPair.of(first.id(), second.id()));
            reviews.recordMerged(new MergedIdentity(first.id(), "Example RSS", Optional.of("rss-9"), Optional.empty()));
        });

        transactions.run(() -> jobs.delete(first.id()));

        assertThat(transactions.inTransaction(reviews::notDuplicates)).isEmpty();
        assertThat(transactions.inTransaction(reviews::mergedIdentities)).isEmpty();
    }
}
