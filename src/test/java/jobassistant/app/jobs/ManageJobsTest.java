package jobassistant.app.jobs;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.PackageBuilder.aPackage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.job.DuplicateFlag;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.MergedIdentity;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryApplications;
import jobassistant.testfixtures.InMemoryDocumentVersions;
import jobassistant.testfixtures.InMemoryDuplicateReviews;
import jobassistant.testfixtures.InMemoryJobRepository;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 5: a possible duplicate can be marked "Not a duplicate" or merged (SRS-19). */
@Tag("unit")
@Tag("SRS-19")
@Tag("SRS-92")
@DisplayName("Managing jobs and possible duplicates")
class ManageJobsTest {

    private final InMemoryJobRepository store = new InMemoryJobRepository();
    private final InMemoryDuplicateReviews reviews = new InMemoryDuplicateReviews();
    private final InMemoryDocumentVersions documents = new InMemoryDocumentVersions();
    private final InMemoryApplications applications = new InMemoryApplications();
    private final ManageJobs manage = new ManageJobs(new ImmediateTransactions(), store, reviews, documents,
            applications);

    private final Job first = aJob().title("Java Developer").company("Acme Corp").location("Manila")
            .url("https://a.example/1").discoveredAt(Instant.parse("2026-12-20T08:00:00Z")).build();
    private final Job second = aJob().source("Example RSS", "rss-9").title("Java Developer").company("Acme Corp")
            .location("Manila").url("https://b.example/9").deadline(LocalDate.of(2027, 1, 31))
            .arrangement(WorkArrangement.HYBRID).description("A longer description.")
            .discoveredAt(Instant.parse("2026-12-21T08:00:00Z")).build();

    @BeforeEach
    void storeBoth() {
        store.save(first);
        store.save(second);
    }

    @Test
    @DisplayName("lists the jobs and flags the later one as a possible duplicate of the earlier one")
    void flags() {
        assertThat(manage.all()).containsExactly(first, second);
        assertThat(manage.flags()).containsExactly(new DuplicateFlag(second, first));
    }

    @Test
    @DisplayName("\"Not a duplicate\" removes the flag and keeps both jobs")
    void notDuplicate() {
        manage.notDuplicate(second.id(), first.id(), UserEditFixture.token());

        assertThat(manage.flags()).isEmpty();
        assertThat(manage.all()).hasSize(2);
    }

    @Test
    @DisplayName("\"Merge\" keeps the earlier job, fills what it does not state from the later one, and removes the later one")
    void merge() {
        Job merged = manage.merge(second.id(), first.id(), UserEditFixture.token());

        assertThat(manage.all()).containsExactly(merged);
        assertThat(merged.id()).isEqualTo(first.id());
        assertThat(merged.url()).hasValue(URI.create("https://a.example/1"));
        assertThat(merged.description()).isEqualTo(first.description());
        assertThat(merged.deadline()).hasValue(LocalDate.of(2027, 1, 31));
        assertThat(merged.arrangement()).isEqualTo(WorkArrangement.HYBRID);
        assertThat(manage.flags()).isEmpty();
    }

    @Test
    @Tag("SRS-44")
    @DisplayName("the merged job's documents go to the kept job")
    void mergeKeepsDocuments() {
        documents.add(new DocumentVersion(DocumentVersionId.random(), second.id(), 1,
                new DocumentBody(DocumentKind.RESUME, "", List.of(), List.of(), ""), Instant.EPOCH));

        manage.merge(second.id(), first.id(), UserEditFixture.token());

        assertThat(documents.findByJob(first.id())).hasSize(1);
        assertThat(documents.findByJob(second.id())).isEmpty();
    }

    @Test
    @Tag("SRS-47")
    @DisplayName("the merged job's application goes to the kept job, and needs approval again")
    void mergeKeepsApplications() {
        ApplicationPackage content = aPackage().job(second.id()).build();
        applications.save(new Application(content, Instant.EPOCH, Optional.empty()));

        manage.merge(second.id(), first.id(), UserEditFixture.token());

        assertThat(applications.findAll()).singleElement().satisfies(moved -> {
            assertThat(moved.content().job()).isEqualTo(first.id());
            assertThat(moved.content().hash()).isNotEqualTo(content.hash());
        });
    }

    @Test
    @Tag("SRS-18")
    @DisplayName("after a merge, the merged-away listing's source identifier and URL point to the kept job")
    void mergeRecordsIdentity() {
        reviews.recordMerged(new MergedIdentity(second.id(), "Old Board", Optional.of("ob-1"), Optional.empty()));

        manage.merge(second.id(), first.id(), UserEditFixture.token());

        assertThat(reviews.mergedIdentities()).contains(
                new MergedIdentity(first.id(), "Example RSS", Optional.of("rss-9"), Optional.of("https://b.example/9")),
                new MergedIdentity(first.id(), "Old Board", Optional.of("ob-1"), Optional.empty()));
    }

    @Test
    @DisplayName("jobs that are not flagged as possible duplicates cannot be merged")
    void mergeOnlyFlagged() {
        Job other = aJob().title("Designer").company("Acme Corp").location("Manila").build();
        store.save(other);

        assertThatThrownBy(() -> manage.merge(other.id(), first.id(), UserEditFixture.token()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Only jobs flagged as possible duplicates can be merged");

        manage.notDuplicate(second.id(), first.id(), UserEditFixture.token());
        assertThatThrownBy(() -> manage.merge(second.id(), first.id(), UserEditFixture.token()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(manage.all()).hasSize(3);
    }

    @Test
    @DisplayName("a job that no longer exists is reported")
    void missingJob() {
        assertThatThrownBy(() -> manage.notDuplicate(JobId.random(), first.id(), UserEditFixture.token()))
                .isInstanceOf(JobNotFoundException.class)
                .hasMessage("That job no longer exists");
    }
}
