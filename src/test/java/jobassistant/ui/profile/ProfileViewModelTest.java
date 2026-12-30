package jobassistant.ui.profile;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import jobassistant.app.knowledge.ManageProfile;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.JobTargets;
import jobassistant.domain.profile.ProfileSuggestion;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryProfileRepository;
import jobassistant.testfixtures.InMemoryTargetsRepository;
import jobassistant.ui.profile.ProfileViewModel.FieldKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The profile form's logic: structured fields (SRS-12) and job targets (SRS-30). */
@Tag("unit")
@DisplayName("Profile view model")
class ProfileViewModelTest {

    private final InMemoryProfileRepository profiles = new InMemoryProfileRepository();
    private final InMemoryTargetsRepository targets = new InMemoryTargetsRepository();
    private ProfileViewModel model;

    @BeforeEach
    void create() {
        model = new ProfileViewModel(new ManageProfile(new ImmediateTransactions(), profiles, targets));
        model.load();
    }

    private void fill(FieldKind kind, String first, String second, String start, String end) {
        model.kind().set(kind);
        model.first().set(first);
        model.second().set(second);
        model.start().set(start);
        model.end().set(end);
    }

    @Nested
    @Tag("SRS-12")
    @DisplayName("Structured fields")
    class Fields {

        @Test
        @DisplayName("an employment is added from the form and described in the list")
        void addsEmployment() {
            fill(FieldKind.EMPLOYMENT, "Acme Corp", "Junior Developer", "2025-06", "2026-03");

            model.add();

            assertThat(profiles.load().fields()).containsExactly(Employment.between(
                    "Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3)));
            assertThat(model.fields()).extracting(FieldRow::text)
                    .containsExactly("Employment: Junior Developer at Acme Corp, 2025-06 to 2026-03");
            assertThat(model.first().get()).isEmpty();
        }

        @Test
        @DisplayName("a blank end means the job is current")
        void ongoing() {
            fill(FieldKind.EMPLOYMENT, "Beta Inc", "Developer", "2026-04", " ");

            model.add();

            assertThat(model.fields()).extracting(FieldRow::text)
                    .containsExactly("Employment: Developer at Beta Inc, 2026-04 to now");
        }

        @Test
        @DisplayName("the labels follow the kind of field")
        void labels() {
            model.kind().set(FieldKind.CERTIFICATION);

            assertThat(model.firstLabel().get()).isEqualTo("Name");
            assertThat(model.secondLabel().get()).isEqualTo("Issuer");
            assertThat(model.startLabel().get()).isEqualTo("Issued (YYYY-MM)");
            assertThat(model.endLabel().get()).isEqualTo("Expires (YYYY-MM, blank if it does not expire)");
        }

        @Test
        @DisplayName("a certification with no expiry is described without one")
        void certification() {
            fill(FieldKind.CERTIFICATION, "CCNA", "Cisco", "2026-01", "");

            model.add();

            assertThat(profiles.load().fields()).containsExactly(Certification.of("CCNA", "Cisco", YearMonth.of(2026, 1)));
            assertThat(model.fields()).extracting(FieldRow::text)
                    .containsExactly("Certification: CCNA from Cisco, issued 2026-01");
        }

        @Test
        @DisplayName("a month that is not YYYY-MM is explained and nothing is saved")
        void badMonth() {
            fill(FieldKind.EDUCATION, "State University", "BS Computer Science", "June 2021", "");

            model.add();

            assertThat(model.error().get()).isEqualTo("Enter the start month as YYYY-MM, for example 2025-06");
            assertThat(profiles.load().fields()).isEmpty();
        }

        @Test
        @DisplayName("an end before the start is refused with the domain's reason")
        void endBeforeStart() {
            fill(FieldKind.EMPLOYMENT, "Acme Corp", "Junior Developer", "2025-06", "2025-01");

            model.add();

            assertThat(model.error().get()).isEqualTo("The end 2025-01 is before the start 2025-06");
        }

        @Test
        @DisplayName("selecting a field fills the form, and saving replaces it in place")
        void editsInPlace() {
            fill(FieldKind.EMPLOYMENT, "Acme Corp", "Junior Developer", "2025-06", "2026-03");
            model.add();
            fill(FieldKind.EDUCATION, "State University", "BS Computer Science", "2021-08", "2025-05");
            model.add();

            model.selected().set(model.fields().get(0));
            assertThat(model.second().get()).isEqualTo("Junior Developer");
            assertThat(model.kind().get()).isEqualTo(FieldKind.EMPLOYMENT);
            model.second().set("Junior Java Developer");
            model.saveChanges();

            assertThat(model.fields()).extracting(FieldRow::text).containsExactly(
                    "Employment: Junior Java Developer at Acme Corp, 2025-06 to 2026-03",
                    "Education: BS Computer Science, State University, 2021-08 to 2025-05");
        }

        @Test
        @DisplayName("removing the selected field takes it out of the profile")
        void removes() {
            fill(FieldKind.EMPLOYMENT, "Acme Corp", "Junior Developer", "2025-06", "2026-03");
            model.add();
            model.selected().set(model.fields().get(0));

            model.remove();

            assertThat(profiles.load().fields()).isEmpty();
            assertThat(model.fields()).isEmpty();
        }

        @Test
        @DisplayName("the kind of a selected field cannot be changed by saving")
        void kindChangeRefused() {
            fill(FieldKind.EMPLOYMENT, "Acme Corp", "Junior Developer", "2025-06", "2026-03");
            model.add();
            model.selected().set(model.fields().get(0));
            model.kind().set(FieldKind.EDUCATION);

            model.saveChanges();

            assertThat(model.error().get()).isEqualTo("An employment can only be replaced by another employment");
        }
    }

    @Nested
    @Tag("SRS-12")
    @Tag("SRS-10")
    @DisplayName("Suggestions from imports")
    class Suggestions {

        private final Employment acme = Employment.between(
                "Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3));
        private final ProfileSuggestion fromResume = new ProfileSuggestion(acme, EvidenceSource.document("resume.pdf"));

        @Test
        @DisplayName("Scenario: an imported employer is offered, and joins the profile only when accepted")
        void acceptJoinsProfile() {
            model.offer(List.of(fromResume));

            assertThat(model.suggestions()).extracting(SuggestionRow::text)
                    .containsExactly("Employment: Junior Developer at Acme Corp, 2025-06 to 2026-03 (from resume.pdf)");
            assertThat(profiles.load().fields()).isEmpty();

            model.selectedSuggestion().set(model.suggestions().get(0));
            model.acceptSuggestion();

            assertThat(profiles.load().fields()).containsExactly(acme);
            assertThat(model.fields()).extracting(FieldRow::text)
                    .containsExactly("Employment: Junior Developer at Acme Corp, 2025-06 to 2026-03");
            assertThat(model.suggestions()).isEmpty();
        }

        @Test
        @DisplayName("dismissing a suggestion drops it and leaves the profile alone")
        void dismiss() {
            model.offer(List.of(fromResume));
            model.selectedSuggestion().set(model.suggestions().get(0));

            model.dismissSuggestion();

            assertThat(model.suggestions()).isEmpty();
            assertThat(profiles.load().fields()).isEmpty();
        }

        @Test
        @DisplayName("the same suggestion offered twice is listed once")
        void offeredOnce() {
            model.offer(List.of(fromResume));
            model.offer(List.of(fromResume));

            assertThat(model.suggestions()).hasSize(1);
        }
    }

    @Nested
    @Tag("SRS-30")
    @DisplayName("Job targets")
    class Targets {

        @Test
        @DisplayName("roles and locations are one per line, arrangements are ticks, and saving stores them")
        void saves() {
            model.roles().set("Java Developer\n\nBackend Engineer\n");
            model.locations().set("Manila");
            model.arrangement(WorkArrangement.REMOTE).set(true);
            model.arrangement(WorkArrangement.HYBRID).set(true);

            model.saveTargets();

            assertThat(targets.load()).isEqualTo(new JobTargets(List.of("Java Developer", "Backend Engineer"),
                    List.of("Manila"), Set.of(WorkArrangement.HYBRID, WorkArrangement.REMOTE)));
            assertThat(model.targetsMessage().get()).isEqualTo("Targets saved");
        }

        @Test
        @DisplayName("stored targets are shown when the view loads")
        void loads() {
            targets.save(new JobTargets(List.of("Java Developer"), List.of("Manila", "Cebu"),
                    Set.of(WorkArrangement.ONSITE)));

            model.load();

            assertThat(model.roles().get()).isEqualTo("Java Developer");
            assertThat(model.locations().get()).isEqualTo("Manila\nCebu");
            assertThat(model.arrangement(WorkArrangement.ONSITE).get()).isTrue();
            assertThat(model.arrangement(WorkArrangement.REMOTE).get()).isFalse();
        }

        @Test
        @DisplayName("a refused entry is explained")
        void refused() {
            model.roles().set("x".repeat(201));

            model.saveTargets();

            assertThat(model.targetsMessage().get()).isEqualTo("A target role must have at most 200 characters");
        }
    }

    @Test
    @Tag("SRS-42")
    @DisplayName("contact details are saved, and an email that is none is refused")
    void contact() {
        model.fullName().set(" Juan Dela Cruz ");
        model.email().set("juan");
        model.saveContact();
        assertThat(model.contactMessage().get()).isEqualTo("Enter the email as name@example.com");
        assertThat(profiles.loadContact()).isEqualTo(ContactDetails.none());

        model.email().set("juan@example.com");
        model.saveContact();

        assertThat(profiles.loadContact()).isEqualTo(new ContactDetails("Juan Dela Cruz", "juan@example.com", "", ""));
        model.fullName().set("");
        model.load();
        assertThat(model.fullName().get()).isEqualTo("Juan Dela Cruz");
    }
}
