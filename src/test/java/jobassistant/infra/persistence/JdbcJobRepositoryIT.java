package jobassistant.infra.persistence;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Jobs and their requirements survive a save and load unchanged (SRS-17, SRS-21, SRS-22). */
@Tag("integration")
@Tag("SRS-17")
@DisplayName("Job repository")
class JdbcJobRepositoryIT {

    private static final List<JobRequirement> REQUIREMENTS = List.of(
            JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java"),
            JobRequirement.required(RequirementCategory.SKILL, "REST API design"),
            JobRequirement.preferred(RequirementCategory.TECHNOLOGY, "Docker"),
            JobRequirement.required(RequirementCategory.QUALIFICATION, "BS Computer Science"));

    @TempDir
    Path folder;

    private H2Vault vault;
    private JdbcTransactions transactions;
    private JdbcJobRepository repository;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        repository = new JdbcJobRepository(transactions);
    }

    @AfterEach
    void close() {
        vault.close();
    }

    private void save(Job job) {
        transactions.run(() -> repository.save(job));
    }

    private Job load(Job job) {
        return transactions.inTransaction(() -> repository.findById(job.id())).orElseThrow();
    }

    @Test
    @Tag("SRS-21")
    @DisplayName("a job with every value stated is loaded with its requirements in order")
    void fullRoundTrip() {
        Job job = aJob().title("Backend Developer").company("Acme Corp").location("Manila")
                .url("https://jobs.example.com/1").source("Example feed", "job-1")
                .description("Build REST APIs in Java.").arrangement(WorkArrangement.HYBRID)
                .minimumYears(2).deadline(LocalDate.of(2027, 1, 10)).postedOn(LocalDate.of(2026, 12, 18))
                .requirements(REQUIREMENTS).build()
                .withRequirements(REQUIREMENTS, AnalysisState.ANALYZED);

        save(job);

        assertThat(load(job)).isEqualTo(job);
    }

    @Test
    @Tag("SRS-22")
    @DisplayName("values the job does not state are loaded as not stated")
    void notStatedRoundTrip() {
        Job job = aJob().build();

        save(job);

        Job loaded = load(job);
        assertThat(loaded).isEqualTo(job);
        assertThat(loaded.deadline()).isEmpty();
        assertThat(loaded.minimumYears()).isEmpty();
        assertThat(loaded.arrangement()).isEqualTo(WorkArrangement.NOT_STATED);
    }

    @Test
    @Tag("SRS-24")
    @DisplayName("saving a job again replaces its requirements")
    void saveReplacesRequirements() {
        Job job = aJob().requirements(REQUIREMENTS).build();
        save(job);

        Job corrected = job.withRequirements(List.of(REQUIREMENTS.get(0)), AnalysisState.ANALYZED);
        save(corrected);

        assertThat(load(job).requirements()).containsExactly(REQUIREMENTS.get(0));
    }

    @Test
    @DisplayName("all jobs are listed, and a deleted job is gone with its requirements")
    void findAllAndDelete() {
        Job first = aJob().title("First").requirements(REQUIREMENTS).build();
        Job second = aJob().title("Second").build();
        save(first);
        save(second);

        assertThat(transactions.inTransaction(repository::findAll)).containsExactlyInAnyOrder(first, second);

        transactions.run(() -> repository.delete(first.id()));

        assertThat(transactions.inTransaction(repository::findAll)).containsExactly(second);
    }
}
