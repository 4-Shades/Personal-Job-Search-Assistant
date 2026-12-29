package jobassistant.infra.persistence;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    @Tag("SRS-22")
    @DisplayName("a job that states no title or company is loaded as not stated")
    void noTitleOrCompany() {
        Job job = Job.builder().source("Manual").description("Build APIs.")
                .discoveredAt(java.time.Instant.parse("2026-12-29T09:30:00Z")).build();

        save(job);

        assertThat(load(job)).isEqualTo(job);
        assertThat(load(job).title()).isEmpty();
        assertThat(load(job).company()).isEmpty();
    }

    @Test
    @Tag("SRS-18")
    @DisplayName("the normalized URL is stored with the job")
    void storesNormalizedUrl() {
        save(aJob().url("HTTPS://Jobs.Example.com/123/?utm_source=feed").build());

        String stored = transactions.inTransaction(() -> Jdbc.call(() -> {
            try (var select = transactions.connection().prepareStatement("SELECT normalized_url FROM job");
                    var rows = select.executeQuery()) {
                rows.next();
                return rows.getString(1);
            }
        }));
        assertThat(stored).isEqualTo("https://jobs.example.com/123");
    }

    @Test
    @Tag("SRS-18")
    @Tag("V12")
    @DisplayName("a unique constraint on source identifier backs the rule, so a second writer cannot insert it too")
    void uniqueSourceId() {
        save(aJob().source("Example RSS", "rss-991").build());

        assertThatThrownBy(() -> save(aJob().source("Example RSS", "rss-991").build()))
                .isInstanceOf(PersistenceException.class);
        save(aJob().source("Other Board", "rss-991").build());
        assertThat(transactions.inTransaction(repository::findAll)).hasSize(2);
    }

    @Test
    @Tag("SRS-18")
    @Tag("V12")
    @DisplayName("a unique constraint on normalized URL backs the rule, while jobs with no URL are not limited")
    void uniqueNormalizedUrl() {
        save(aJob().url("https://jobs.example.com/123").build());

        assertThatThrownBy(() -> save(aJob().url("https://jobs.example.com/123/#apply").build()))
                .isInstanceOf(PersistenceException.class);
        save(aJob().build());
        save(aJob().build());
        assertThat(transactions.inTransaction(repository::findAll)).hasSize(3);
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
