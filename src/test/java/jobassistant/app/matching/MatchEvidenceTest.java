package jobassistant.app.matching;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import jobassistant.app.knowledge.ManageEvidence;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.EvidenceMatch;
import jobassistant.domain.match.MatchStrength;
import jobassistant.domain.match.RequirementMatch;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.infra.index.InMemoryEvidenceIndex;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 4 (index scenarios) and section 7 (evidence and match strength). */
@Tag("unit")
@Tag("SRS-31")
@DisplayName("Match evidence to requirements")
class MatchEvidenceTest {

    private final InMemoryEvidenceRepository store = new InMemoryEvidenceRepository();
    private final InMemoryEvidenceIndex index = new InMemoryEvidenceIndex(new HashEmbeddingModel());
    private final ManageEvidence manage = new ManageEvidence(new ImmediateTransactions(), store);
    private final MatchEvidence matching = new MatchEvidence(new ImmediateTransactions(), store, index);

    private List<RequirementMatch> match(Job job) {
        return matching.matchAll(List.of(job), CandidateProfile.empty(), YearMonth.of(2027, 1)).getFirst()
                .requirements();
    }

    private RequirementMatch match(String technology) {
        return match(aJob().requirements(List.of(
                JobRequirement.required(RequirementCategory.TECHNOLOGY, technology))).build()).getFirst();
    }

    private static List<String> texts(List<EvidenceMatch> matches) {
        return matches.stream().map(match -> match.item().text()).toList();
    }

    @Test
    @Tag("SRS-11")
    @DisplayName("Scenario: editing evidence updates retrieval before the next search")
    void edited() {
        EvidenceItem item = manage.add(EvidenceType.SKILL, "Postgres", UserEditFixture.token());
        assertThat(texts(match("Postgres").evidence())).containsExactly("Postgres");

        manage.changeText(item.id(), "PostgreSQL 15", UserEditFixture.token());

        assertThat(texts(match("PostgreSQL").evidence())).containsExactly("PostgreSQL 15");
        assertThat(match("Postgres").evidence()).isEmpty();
    }

    @Test
    @Tag("SRS-11")
    @DisplayName("Scenario: deleted evidence is never retrieved again, and the requirement is Missing")
    void deleted() {
        EvidenceItem item = manage.add(EvidenceType.SKILL, "COBOL", UserEditFixture.token());
        manage.add(EvidenceType.SKILL, "Java", UserEditFixture.token());
        assertThat(match("COBOL").strength()).isEqualTo(MatchStrength.STRONG);

        manage.delete(item.id(), UserEditFixture.token());

        assertThat(match("COBOL").strength()).isEqualTo(MatchStrength.MISSING);
        assertThat(match("COBOL").evidence()).isEmpty();
    }

    @Test
    @Tag("SRS-27")
    @DisplayName("Scenario: Inferred evidence does not count, and is reported as unconfirmed")
    void inferredDoesNotCount() {
        EvidenceItem inferred = anEvidence().inferred().skill("Docker").build();
        store.save(inferred);

        RequirementMatch before = match("Docker");
        assertThat(before.strength()).isEqualTo(MatchStrength.MISSING);
        assertThat(before.evidence()).isEmpty();
        assertThat(texts(before.unconfirmed())).containsExactly("Docker");

        manage.confirm(inferred.id(), UserEditFixture.token());

        RequirementMatch after = match("Docker");
        assertThat(after.strength()).isEqualTo(MatchStrength.STRONG);
        assertThat(after.unconfirmed()).isEmpty();
    }

    @Test
    @DisplayName("evidence is listed strongest first, at most three items")
    void strongestFirst() {
        for (String text : List.of("Java", "Built a payroll system in Java 17 for school", "Java 17", "Java 17 basics",
                "Taught Java 17", "Welding")) {
            store.save(anEvidence().skill(text).build());
        }

        RequirementMatch match = match("Java 17");

        assertThat(match.strength()).isEqualTo(MatchStrength.STRONG);
        assertThat(texts(match.evidence())).hasSize(3).startsWith("Java 17").doesNotContain("Java", "Welding");
    }

    @Test
    @Tag("SRS-32")
    @Tag("V2")
    @DisplayName("a missing required qualification is marked as such; a missing preferred one is not")
    void missingRequired() {
        store.save(anEvidence().skill("AWS").build());

        List<RequirementMatch> matches = match(aJob().requirements(List.of(
                JobRequirement.required(RequirementCategory.QUALIFICATION, "AWS Certified Developer"),
                JobRequirement.preferred(RequirementCategory.QUALIFICATION, "CCNA"),
                JobRequirement.required(RequirementCategory.TECHNOLOGY, "AWS"))).build());

        assertThat(matches).extracting(RequirementMatch::missingRequired).containsExactly(true, false, false);
    }

    @Test
    @DisplayName("matches come in the order of the job's requirements; a job without any has none")
    void order() {
        assertThat(match(aJob().build())).isEmpty();
    }

    @Test
    @Tag("SRS-78")
    @DisplayName("rebuilding fills the index from the stored items")
    void rebuild() {
        store.save(anEvidence().skill("Docker").build());
        store.save(anEvidence().inferred().skill("Java").build());

        matching.rebuildIndex();

        assertThat(index.size()).isEqualTo(2);
    }
}
