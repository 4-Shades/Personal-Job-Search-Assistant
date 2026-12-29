package jobassistant.app.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.profile.ProfileSuggestion;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.JobTargets;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryProfileRepository;
import jobassistant.testfixtures.InMemoryTargetsRepository;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The profile form: structured fields (SRS-12) and job targets (SRS-30). */
@Tag("usecase")
@DisplayName("Manage profile")
class ManageProfileTest {

    private static final Employment ACME = Employment.between(
            "Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3));
    private static final Employment BETA = Employment.ongoing("Beta Inc", "Developer", YearMonth.of(2026, 4));

    private final InMemoryProfileRepository profiles = new InMemoryProfileRepository();
    private final InMemoryTargetsRepository targets = new InMemoryTargetsRepository();
    private final ManageProfile manage = new ManageProfile(new ImmediateTransactions(), profiles, targets);

    @Test
    @Tag("SRS-12")
    @DisplayName("adding, replacing and removing a field is saved each time")
    void fieldsAreSaved() {
        manage.add(ACME, UserEditFixture.token());
        assertThat(profiles.load().fields()).containsExactly(ACME);

        Employment corrected = Employment.between(
                "Acme Corp", "Junior Java Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3));
        manage.replace(ACME, corrected, UserEditFixture.token());
        assertThat(profiles.load().fields()).containsExactly(corrected);

        manage.add(BETA, UserEditFixture.token());
        manage.remove(corrected, UserEditFixture.token());
        assertThat(manage.profile().fields()).containsExactly(BETA);
    }

    @Test
    @Tag("SRS-12")
    @DisplayName("accepting a suggestion adds its field to the profile")
    void acceptsSuggestion() {
        manage.accept(new ProfileSuggestion(ACME, EvidenceSource.document("resume.pdf")), UserEditFixture.token());

        assertThat(profiles.load().fields()).containsExactly(ACME);
    }

    @Test
    @Tag("SRS-30")
    @DisplayName("target roles, locations and work arrangements are saved and loaded")
    void targetsAreSaved() {
        JobTargets wanted = new JobTargets(List.of("Java Developer"), List.of("Manila", "Remote"),
                Set.of(WorkArrangement.REMOTE, WorkArrangement.HYBRID));

        manage.saveTargets(wanted);

        assertThat(manage.targets()).isEqualTo(wanted);
    }

    @Test
    @Tag("SRS-30")
    @DisplayName("a new profile has no targets")
    void noTargetsYet() {
        assertThat(manage.targets()).isEqualTo(JobTargets.none());
    }
}
