package jobassistant.app.matching;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.Factor;
import jobassistant.domain.match.InvalidWeightsException;
import jobassistant.domain.match.JobScore;
import jobassistant.domain.match.MatchStrength;
import jobassistant.domain.match.Weights;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.JobTargets;
import jobassistant.infra.index.InMemoryEvidenceIndex;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.JobBuilder;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 7: scores from the vault's evidence, profile, targets and weights. */
@Tag("unit")
@Tag("SRS-26")
@DisplayName("Score jobs")
class ScoreJobsTest {

    private final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final HashEmbeddingModel embedding = new HashEmbeddingModel();
    private final ScoreJobs scoring = new ScoreJobs(vault.transactions(), vault.jobs(),
            new MatchEvidence(vault.transactions(), vault.evidence(), new InMemoryEvidenceIndex(embedding)),
            vault.profile(), vault.targets(), vault.settings(),
            Clock.fixed(Instant.parse("2027-01-15T00:00:00Z"), ZoneOffset.UTC));

    private static final JobRequirement DOCKER =
            JobRequirement.required(RequirementCategory.TECHNOLOGY, "Docker");

    private Job analyzed(JobBuilder job, JobRequirement... requirements) {
        Job saved = job.build().withRequirements(List.of(requirements), AnalysisState.ANALYZED);
        vault.jobs().save(saved);
        return saved;
    }

    private JobScore only() {
        return scoring.scoreAll().getFirst();
    }

    private static double score(JobScore score) {
        return score.result().score().orElseThrow();
    }

    @Test
    @DisplayName("every analyzed job is scored, and no other")
    void analyzedOnly() {
        vault.jobs().save(aJob().build());
        Job second = analyzed(aJob(), DOCKER);
        Job third = analyzed(aJob());

        assertThat(scoring.scoreAll()).extracting(score -> score.job().id()).containsExactly(second.id(), third.id());
    }

    @Test
    @Tag("SRS-27")
    @DisplayName("Scenario: confirming evidence raises the score; until then it does not count")
    void onlyVerifiedCounts() {
        EvidenceItem inferred = anEvidence().inferred().skill("Docker").build();
        EvidenceItem project = anEvidence().inferred().project("Software Engineer Docker").build();
        vault.evidence().save(inferred);
        vault.evidence().save(project);
        analyzed(aJob(), DOCKER);

        JobScore before = only();
        assertThat(before.matches().getFirst().strength()).isEqualTo(MatchStrength.MISSING);
        assertThat(before.matches().getFirst().unconfirmed()).isNotEmpty();
        assertThat(score(before)).as("neither the skill nor the project counts").isZero();

        vault.evidence().save(inferred.confirm(UserEditFixture.token()));
        double withSkill = score(only());
        vault.evidence().save(project.confirm(UserEditFixture.token()));

        assertThat(withSkill).isPositive();
        assertThat(score(only())).isGreaterThan(withSkill);
        assertThat(only().missingRequired()).isEmpty();
    }

    @Test
    @Tag("SRS-29")
    @DisplayName("Scenario: valid new weights rescore every job; invalid ones change nothing")
    void weightsRescoreEveryJob() {
        vault.evidence().save(anEvidence().skill("Docker").build());
        for (int i = 0; i < 3; i++) {
            analyzed(aJob(), DOCKER, JobRequirement.required(RequirementCategory.SKILL, "Mentoring " + i));
        }
        ManageWeights weights = new ManageWeights(vault.transactions(), vault.settings());
        assertThat(weights.current()).isEqualTo(Weights.defaults());
        List<Double> before = scoring.scoreAll().stream().map(ScoreJobsTest::score).toList();

        weights.save(Weights.of(0.20, 0.20, 0.20, 0.20, 0.20));

        List<JobScore> after = scoring.scoreAll();
        assertThat(after).hasSize(3).allSatisfy(score ->
                assertThat(score.result().contribution(Factor.SKILLS).configuredWeight()).isEqualTo(0.20));
        assertThat(after.stream().map(ScoreJobsTest::score).toList()).doesNotContainAnyElementsOf(before);
        assertThatThrownBy(() -> weights.save(Weights.of(0.40, 0.25, 0.20, 0.15, 0.10)))
                .isInstanceOf(InvalidWeightsException.class);
        assertThat(weights.current()).isEqualTo(Weights.of(0.20, 0.20, 0.20, 0.20, 0.20));
    }

    @Test
    @Tag("SRS-32")
    @Tag("V2")
    @DisplayName("a required certification is Missing until the profile holds it, and an expired one does not help")
    void certificationInProfile() {
        analyzed(aJob(), JobRequirement.required(RequirementCategory.QUALIFICATION, "AWS Certified Developer"));
        assertThat(only().missingRequired()).extracting(match -> match.requirement().text())
                .containsExactly("AWS Certified Developer");

        hold(Certification.expiring("AWS Certified Developer", "Amazon", YearMonth.of(2020, 1), YearMonth.of(2023, 1)));
        assertThat(only().missingRequired()).hasSize(1);

        hold(Certification.of("AWS Certified Developer", "Amazon", YearMonth.of(2026, 1)));
        assertThat(only().missingRequired()).isEmpty();
        assertThat(only().result().contribution(Factor.EXPERIENCE).value()).hasValue(1.0);
    }

    private void hold(Certification certification) {
        vault.profile().save(CandidateProfile.empty().add(certification, UserEditFixture.token()));
    }

    @Test
    @Tag("SRS-30")
    @DisplayName("changing the targets changes factor C")
    void targets() {
        analyzed(aJob().title("Backend Developer").location("Cebu"));
        assertThat(only().result().excluded()).contains(Factor.CAREER);

        vault.targets().save(new JobTargets(List.of("Backend Developer"), List.of("Manila"), Set.of()));

        assertThat(only().result().contribution(Factor.CAREER).value()).hasValue(0.5);
    }

    @Test
    @DisplayName("scoring again without a change embeds nothing again")
    void cheapToRepeat() {
        vault.evidence().save(anEvidence().skill("Docker").build());
        analyzed(aJob(), DOCKER);
        scoring.scoreAll();
        int embedded = embedding.embedded().size();
        vault.evidence().save(anEvidence().skill("Kubernetes").build());

        scoring.scoreAll();

        assertThat(embedding.embedded()).hasSize(embedded + 1).last().isEqualTo("Kubernetes");
    }
}
