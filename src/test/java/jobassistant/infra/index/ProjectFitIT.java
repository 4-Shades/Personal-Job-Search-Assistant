package jobassistant.infra.index;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.Factor;
import jobassistant.domain.match.FactorRules;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.JobTargets;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The limits of factor P with the real embedding model, on synthetic roles and projects (decision 0012). */
@Tag("integration")
@Tag("SRS-26")
@DisplayName("Project relevance with the real model")
class ProjectFitIT {

    private static final YearMonth TODAY = YearMonth.of(2027, 1);

    private final InMemoryEvidenceRepository store = new InMemoryEvidenceRepository();
    private final MatchEvidence matching = new MatchEvidence(new ImmediateTransactions(), store,
            new InMemoryEvidenceIndex(new BgeEmbeddingModel()));

    private double relevance(String title, String... skills) {
        Job job = aJob().title(title).requirements(Arrays.stream(skills)
                .map(skill -> JobRequirement.required(RequirementCategory.SKILL, skill)).toList()).build();
        var found = matching.matchAll(List.of(job), CandidateProfile.empty(), TODAY).getFirst();
        return FactorRules.evaluate(job, found.requirements(), found.projects(), CandidateProfile.empty(),
                JobTargets.none(), TODAY).values().value(Factor.PROJECTS).orElseThrow();
    }

    @Test
    @DisplayName("projects for the role count fully or nearly, and projects for another field do not")
    void relatedAndUnrelated() {
        store.save(anEvidence().project("Built a REST API for inventory tracking with Spring Boot and PostgreSQL").build());
        store.save(anEvidence().project("Developed an Android attendance app in Kotlin using Firebase").build());

        assertThat(relevance("Junior Java Developer", "Java", "Spring Boot", "REST API design", "SQL")).isGreaterThan(0.8);
        assertThat(relevance("Android Developer", "Kotlin", "Android SDK", "Firebase")).isGreaterThan(0.8);
        assertThat(relevance("Registered Nurse", "patient care", "medication administration")).isLessThan(0.2);
        assertThat(relevance("Accountant", "bookkeeping", "tax filing", "Excel")).isLessThan(0.2);
    }
}
