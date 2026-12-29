package jobassistant.infra.index;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.RequirementMatch;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** BDD.md "The index is rebuilt at start" (SRS-78), across a real lock and unlock. */
@Tag("integration")
@Tag("SRS-78")
@DisplayName("Rebuilding the evidence index")
class EvidenceIndexRebuildIT {

    @TempDir
    Path root;

    @Test
    @DisplayName("500 stored items are all in the index after unlock, with the same results as before")
    void sameResultsAfterUnlock() {
        H2Vaults vaults = new H2Vaults(VaultFixture.settings());
        Job job = aJob().requirements(List.of(
                JobRequirement.required(RequirementCategory.TECHNOLOGY, "Docker"),
                JobRequirement.required(RequirementCategory.SKILL, "item number 250"))).build();
        List<RequirementMatch> before;
        try (VaultSession session = vaults.create(root.resolve("data"), VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> {
                for (int i = 1; i < 500; i++) {
                    session.evidence().save(anEvidence().project("Synthetic item number " + i).build());
                }
                session.evidence().save(anEvidence().inferred().skill("Docker").build());
            });
            before = matching(session, new InMemoryEvidenceIndex(new HashEmbeddingModel())).matchAll(
                    List.of(job), CandidateProfile.empty(), YearMonth.of(2027, 1)).getFirst().requirements();
        }

        try (VaultSession session = vaults.open(root.resolve("data"), VaultFixture.PASSPHRASE.toCharArray())) {
            var index = new InMemoryEvidenceIndex(new HashEmbeddingModel());
            MatchEvidence matching = matching(session, index);

            matching.rebuildIndex();

            assertThat(index.size()).isEqualTo(500);
            assertThat(matching.matchAll(List.of(job), CandidateProfile.empty(), YearMonth.of(2027, 1)).getFirst()
                    .requirements()).isEqualTo(before);
        }
        assertThat(before.get(0).unconfirmed()).hasSize(1);
        assertThat(before.get(1).evidence()).isNotEmpty();
    }

    private static MatchEvidence matching(VaultSession session, InMemoryEvidenceIndex index) {
        return new MatchEvidence(session.transactions(), session.evidence(), index);
    }
}
