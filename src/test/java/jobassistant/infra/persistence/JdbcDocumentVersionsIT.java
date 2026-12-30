package jobassistant.infra.persistence;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import jobassistant.domain.document.Claim;
import jobassistant.domain.document.ClaimId;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.document.Section;
import jobassistant.domain.document.SectionClaim;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.job.Job;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("integration")
@Tag("SRS-44")
@DisplayName("Document versions in the vault")
class JdbcDocumentVersionsIT {

    private static final Instant NOW = Instant.parse("2026-12-29T08:00:00Z");

    @TempDir
    Path folder;

    private final Job job = aJob().build();
    private final Job other = aJob().title("Other").build();
    private H2Vault vault;
    private JdbcTransactions transactions;
    private JdbcJobRepository jobs;
    private JdbcDocumentVersions versions;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        jobs = new JdbcJobRepository(transactions);
        versions = new JdbcDocumentVersions(transactions);
        transactions.run(() -> {
            jobs.save(job);
            jobs.save(other);
        });
    }

    @AfterEach
    void close() {
        vault.close();
    }

    private static DocumentVersion resume(Job job, int number) {
        return new DocumentVersion(DocumentVersionId.random(), job.id(), number, new DocumentBody(DocumentKind.RESUME, "",
                List.of(Employment.between("Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3)),
                        Education.ongoing("Example University", "BS Example", YearMonth.of(2023, 8)),
                        Certification.of("Example Certified", "Example Institute", YearMonth.of(2025, 1))),
                List.of(new SectionClaim(Section.PROJECTS, new Claim(ClaimId.random(), "Built an API – version " + number,
                                Set.of(EvidenceId.random(), EvidenceId.random()))),
                        new SectionClaim(Section.SKILLS, new Claim(ClaimId.random(), "Java", Set.of()))), ""),
                NOW.plusSeconds(number));
    }

    private static DocumentVersion letter(Job job, int number) {
        return new DocumentVersion(DocumentVersionId.random(), job.id(), number, new DocumentBody(
                DocumentKind.COVER_LETTER, "Dear Hiring Manager,\nI am applying.", List.of(), List.of(new SectionClaim(
                        Section.LETTER, new Claim(ClaimId.random(), "I use Java.", Set.of(EvidenceId.random())))),
                "Thank you."), NOW);
    }

    private void add(DocumentVersion... all) {
        transactions.run(() -> List.of(all).forEach(versions::add));
    }

    private List<DocumentVersion> stored(Job of) {
        return transactions.inTransaction(() -> versions.findByJob(of.id()));
    }

    @Test
    @Tag("SRS-37")
    @DisplayName("fields, claims, order and evidence links come back as they were saved")
    void roundTrip() {
        DocumentVersion resume = resume(job, 1);
        DocumentVersion letter = letter(job, 1);
        add(resume, letter);

        assertThat(stored(job)).containsExactlyInAnyOrder(resume, letter);
        assertThat(stored(other)).isEmpty();
    }

    @Test
    @DisplayName("a claim edited in version 2 keeps its id, and version 1 is unchanged")
    void sameClaimInTwoVersions() {
        DocumentVersion first = resume(job, 1);
        SectionClaim claim = first.body().claims().getFirst();
        DocumentVersion second = new DocumentVersion(DocumentVersionId.random(), job.id(), 2, new DocumentBody(
                DocumentKind.RESUME, "", first.body().fields(),
                List.of(new SectionClaim(claim.section(), claim.claim().withText("Built an API"))), ""),
                NOW.plusSeconds(60));
        add(first);
        add(second);

        assertThat(stored(job)).containsExactly(first, second);
    }

    @Test
    @DisplayName("a saved version cannot be replaced")
    void notReplaced() {
        DocumentVersion first = resume(job, 1);
        add(first);

        assertThatThrownBy(() -> add(resume(job, 1))).isInstanceOf(PersistenceException.class);
        assertThatThrownBy(() -> add(new DocumentVersion(first.id(), job.id(), 2, first.body(), NOW)))
                .isInstanceOf(PersistenceException.class);
        assertThat(stored(job)).containsExactly(first);
    }

    @Test
    @Tag("SRS-19")
    @DisplayName("a job with documents cannot be deleted until they move to the job it is merged into")
    void merge() {
        DocumentVersion kept = resume(other, 1);
        DocumentVersion moved = resume(job, 1);
        DocumentVersion movedLetter = letter(job, 1);
        add(kept, moved, movedLetter);
        assertThatThrownBy(() -> transactions.run(() -> jobs.delete(job.id()))).isInstanceOf(PersistenceException.class);

        transactions.run(() -> {
            versions.moveAll(job.id(), other.id());
            jobs.delete(job.id());
        });

        assertThat(stored(job)).isEmpty();
        assertThat(stored(other)).containsExactlyInAnyOrder(kept,
                new DocumentVersion(moved.id(), other.id(), 2, moved.body(), moved.createdAt()),
                new DocumentVersion(movedLetter.id(), other.id(), 1, movedLetter.body(), movedLetter.createdAt()));
    }
}
