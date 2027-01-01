package jobassistant.app.jobs;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryApplications;
import jobassistant.testfixtures.InMemoryDocumentVersions;
import jobassistant.testfixtures.InMemoryDuplicateReviews;
import jobassistant.testfixtures.InMemoryJobRepository;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 6: the user corrects what extraction found (SRS-24). */
@Tag("unit")
@Tag("SRS-24")
@DisplayName("Correcting requirements")
class CorrectRequirementsTest {

    private static final JobRequirement JAVASCRIPT =
            JobRequirement.required(RequirementCategory.TECHNOLOGY, "Javascript");
    private static final JobRequirement JAVA = JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java");
    private static final JobRequirement SQL = JobRequirement.preferred(RequirementCategory.TECHNOLOGY, "SQL");

    private final InMemoryJobRepository store = new InMemoryJobRepository();
    private final ManageJobs manage =
            new ManageJobs(new ImmediateTransactions(), store, new InMemoryDuplicateReviews(),
                    new InMemoryDocumentVersions(), new InMemoryApplications());

    private Job saved(AnalysisState state, JobRequirement... requirements) {
        Job job = aJob().build().withRequirements(List.of(requirements), state);
        store.save(job);
        return job;
    }

    private Job stored(Job job) {
        return store.findById(job.id()).orElseThrow();
    }

    @Test
    @DisplayName("Scenario: a corrected requirement is stored in its place")
    void replace() {
        Job job = saved(AnalysisState.ANALYZED, JAVASCRIPT, SQL);

        manage.replaceRequirement(job.id(), JAVASCRIPT, JAVA, UserEditFixture.token());

        assertThat(stored(job).requirements()).containsExactly(JAVA, SQL);
    }

    @Test
    @DisplayName("one can be added and removed; a job that needed review is then analyzed")
    void addAndRemove() {
        Job job = saved(AnalysisState.NEEDS_REVIEW);

        manage.addRequirement(job.id(), JAVA, UserEditFixture.token());
        manage.addRequirement(job.id(), SQL, UserEditFixture.token());
        manage.removeRequirement(job.id(), JAVA, UserEditFixture.token());

        assertThat(stored(job).requirements()).containsExactly(SQL);
        assertThat(stored(job).analysisState()).isEqualTo(AnalysisState.ANALYZED);
    }

    @Test
    @DisplayName("the same requirement is not listed twice, ignoring case; changing only required or case is fine")
    void repeats() {
        Job job = saved(AnalysisState.ANALYZED, JAVA, SQL);

        assertThatIllegalArgumentException().isThrownBy(() -> manage.addRequirement(job.id(),
                JobRequirement.preferred(RequirementCategory.TECHNOLOGY, "java"), UserEditFixture.token()))
                .withMessage("\"java\" is already listed as a technology");
        assertThatIllegalArgumentException().isThrownBy(() -> manage.replaceRequirement(job.id(), SQL, JAVA,
                UserEditFixture.token()));
        JobRequirement preferred = JobRequirement.preferred(RequirementCategory.TECHNOLOGY, "JAVA");
        manage.replaceRequirement(job.id(), JAVA, preferred, UserEditFixture.token());

        assertThat(stored(job).requirements()).containsExactly(preferred, SQL);
    }

    @Test
    @DisplayName("the years, work arrangement and deadline can be corrected, also to not stated")
    void stated() {
        Job job = saved(AnalysisState.ANALYZED, JAVA);

        manage.correctStated(job.id(), WorkArrangement.REMOTE, OptionalInt.of(3),
                Optional.of(LocalDate.of(2027, 2, 1)), UserEditFixture.token());

        assertThat(stored(job).arrangement()).isEqualTo(WorkArrangement.REMOTE);
        assertThat(stored(job).minimumYears()).hasValue(3);
        assertThat(stored(job).deadline()).hasValue(LocalDate.of(2027, 2, 1));
        assertThat(stored(job).requirements()).containsExactly(JAVA);

        manage.correctStated(job.id(), WorkArrangement.NOT_STATED, OptionalInt.empty(), Optional.empty(),
                UserEditFixture.token());

        assertThat(stored(job).minimumYears()).isEmpty();
        assertThat(stored(job).deadline()).isEmpty();
    }

    @Test
    @DisplayName("a requirement or job that is gone is reported")
    void gone() {
        Job job = saved(AnalysisState.ANALYZED, JAVA);

        assertThatIllegalArgumentException().isThrownBy(() -> manage.replaceRequirement(job.id(), SQL, JAVASCRIPT,
                UserEditFixture.token())).withMessage("\"SQL\" is no longer listed for this job");
        assertThatThrownBy(() -> manage.addRequirement(aJob().build().id(), SQL, UserEditFixture.token()))
                .isInstanceOf(JobNotFoundException.class);
        assertThatThrownBy(() -> manage.addRequirement(job.id(), SQL, null)).isInstanceOf(NullPointerException.class);
    }
}
