package jobassistant.infra.persistence;

import static jobassistant.testfixtures.DocumentBuilder.aLetter;
import static jobassistant.testfixtures.DocumentBuilder.aResume;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.application.ApplyManually;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.ApprovalGate;
import jobassistant.domain.application.NotApprovedException;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.PackagedDocument;
import jobassistant.domain.application.SubmissionAttempt;
import jobassistant.domain.application.SubmissionAttempt.State;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.job.Job;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.UserApprovalFixture;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Applications, approvals and attempts in a real vault, across restarts. */
@Tag("integration")
@Tag("SRS-45")
@Tag("SRS-50")
@DisplayName("Applications in the vault")
class JdbcApplicationsIT {

    private static final Instant NOW = Instant.parse("2027-01-15T08:00:00.123456789Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @TempDir
    Path folder;

    private final Job job = aJob().build();
    private final DocumentVersion resume = version(1, aResume().build());
    private final DocumentVersion newer = version(2, aResume().build());
    private final DocumentVersion letter = version(1, aLetter().build());
    // Not in the order of the kinds, so a lost order would give another hash.
    private final ApplicationPackage content = ApplicationPackage.prepare(PackageId.random(), job.id(),
            Optional.of(URI.create("https://jobs.example.com/apply/1")),
            List.of(packaged(letter, new byte[] {0, -1, 127}), packaged(resume, new byte[70_000])),
            Map.of("Full name", "Zoë Dela Cruz", "Expected salary", "40000"));

    private DocumentVersion version(int number, DocumentBody body) {
        return new DocumentVersion(DocumentVersionId.random(), job.id(), number, body, Instant.EPOCH);
    }

    private static PackagedDocument packaged(DocumentVersion version, byte[] bytes) {
        return new PackagedDocument(version.kind(), version.id(), bytes);
    }

    private void create() {
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(folder,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                session.jobs().save(job);
                List.of(resume, newer, letter).forEach(session.documentVersions()::add);
                session.applications().save(new Application(content, NOW, Optional.empty()));
            });
        }
    }

    private VaultSession open() {
        return new H2Vaults(VaultFixture.settings()).open(folder, VaultFixture.PASSPHRASE.toCharArray());
    }

    private static Application only(VaultSession session) {
        List<Application> all = session.transactions().inTransaction(() -> session.applications().findAll());
        assertThat(all).hasSize(1);
        return all.getFirst();
    }

    @Test
    @Tag("SRS-46")
    @Tag("SRS-47")
    @Tag("V4")
    @DisplayName("an approval still counts after a restart, and a change after the restart voids it")
    void approvalAcrossRestarts() {
        create();
        try (VaultSession session = open()) {
            new ApprovalGate(session.approvals(), CLOCK).approve(only(session).content(), UserApprovalFixture.token());
        }
        try (VaultSession session = open()) {
            ApprovalGate gate = new ApprovalGate(session.approvals(), CLOCK);
            Application stored = only(session);
            assertThat(stored.content().hash()).isEqualTo(content.hash());
            assertThat(stored.preparedAt()).isEqualTo(NOW);
            assertThat(gate.approvalOf(stored.content())).hasValueSatisfying(approval ->
                    assertThat(approval.approvedAt()).isEqualTo(NOW));

            ApplicationPackage there = stored.content().withField("Expected salary", "45000");
            Application back = stored.withContent(there.withField("Expected salary", "40000")
                    .withoutField("Full name").withField("Full name", "Zoë Dela Cruz"));
            session.transactions().run(() -> session.applications().save(back));
        }
        try (VaultSession session = open()) {
            Application stored = only(session);
            assertThat(stored.content().fields()).isEqualTo(content.fields());
            assertThat(new ApprovalGate(session.approvals(), CLOCK).isApproved(stored.content())).isFalse();
        }
    }

    @Test
    @DisplayName("a replaced document and a removed field are gone")
    void replaces() {
        create();
        try (VaultSession session = open()) {
            ApplicationPackage changed = content.withDocument(packaged(newer, new byte[] {1}))
                    .withoutField("Expected salary");
            session.transactions().run(() -> session.applications().save(
                    new Application(changed, NOW, Optional.empty())));

            assertThat(only(session).content().hash()).isEqualTo(changed.hash());
        }
    }

    @Test
    @Tag("SRS-46")
    @Tag("V4")
    @DisplayName("a refused request stays recorded, and marking it applied keeps the time and the versions")
    void attempts() {
        create();
        try (VaultSession session = open()) {
            ApprovalGate gate = new ApprovalGate(session.approvals(), CLOCK);
            ApplyManually apply = new ApplyManually(session.transactions(), session.applications(), gate,
                    session.submissionLog(), page -> { }, CLOCK);
            assertThatThrownBy(() -> apply.markApplied(content.id())).isInstanceOf(NotApprovedException.class);
            gate.approve(only(session).content(), UserApprovalFixture.token());
            apply.markApplied(content.id());
        }
        try (VaultSession session = open()) {
            assertThat(session.submissionLog().of(content.id())).containsExactly(
                    new SubmissionAttempt(content.id(), content.hash(), NOW, State.REFUSED),
                    new SubmissionAttempt(content.id(), content.hash(), NOW, State.SENT));
            assertThat(only(session).appliedAt()).hasValue(NOW);
            assertThat(only(session).content().documents()).isEqualTo(content.documents());
        }
    }

    @Test
    @DisplayName("applications of a merged job move to the kept job, so the merged one can be deleted")
    void moves() {
        create();
        Job kept = aJob().url("https://b.example/9").build();
        try (VaultSession session = open()) {
            session.transactions().run(() -> {
                session.jobs().save(kept);
                session.documentVersions().moveAll(job.id(), kept.id());
                session.applications().moveAll(job.id(), kept.id());
                session.jobs().delete(job.id());
            });

            assertThat(only(session).content().job()).isEqualTo(kept.id());
        }
    }
}
