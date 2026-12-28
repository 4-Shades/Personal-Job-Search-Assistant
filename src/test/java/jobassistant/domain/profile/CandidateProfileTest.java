package jobassistant.domain.profile;

import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.YearMonth;
import jobassistant.domain.UserEdit;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** TDD.md test list 6.11. BDD.md section 4, the structured field scenarios. */
@Tag("unit")
@Tag("SRS-12")
@DisplayName("Candidate profile")
class CandidateProfileTest {

    private static final Employment ACME = Employment.between(
            "Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3));

    private final UserEdit edit = UserEditFixture.token();

    @Nested
    @DisplayName("Scenario: structured fields are only changed by the user")
    class UserChanges {

        @Test
        @DisplayName("the user can add an employer with title and dates")
        void userAddsEmployment() {
            CandidateProfile profile = CandidateProfile.empty().add(ACME, edit);

            assertThat(profile.employments()).containsExactly(ACME);
        }

        @Test
        @DisplayName("the user can replace and remove a field")
        void userReplacesAndRemoves() {
            CandidateProfile profile = aProfile().employment(ACME).build();
            Employment promoted = Employment.ongoing("Acme Corp", "Developer", YearMonth.of(2025, 6));

            CandidateProfile replaced = profile.replace(ACME, promoted, edit);
            CandidateProfile removed = replaced.remove(promoted, edit);

            assertThat(replaced.employments()).containsExactly(promoted);
            assertThat(removed.employments()).isEmpty();
        }

        @Test
        @DisplayName("a change gives a new profile and leaves the old one as it was")
        void profileIsImmutable() {
            CandidateProfile profile = aProfile().employment(ACME).build();

            profile.remove(ACME, edit);

            assertThat(profile.employments()).containsExactly(ACME);
            assertThatThrownBy(() -> profile.employments().clear())
                    .isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        @DisplayName("every change needs a user edit")
        void everyChangeNeedsUserEdit() {
            CandidateProfile profile = aProfile().employment(ACME).build();
            Certification cert = Certification.of("CCNA", "Cisco", YearMonth.of(2026, 1));

            assertThatThrownBy(() -> profile.add(cert, null)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> profile.remove(ACME, null)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> profile.replace(ACME, ACME, null)).isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("adding a field the profile already holds adds no duplicate")
        void noDuplicates() {
            CandidateProfile profile = aProfile().employment(ACME).build();

            assertThat(profile.add(ACME, edit).employments()).containsExactly(ACME);
        }

        @Test
        @DisplayName("replacing a field the profile does not hold is refused")
        void replaceMissingRefused() {
            CandidateProfile profile = CandidateProfile.empty();

            assertThatThrownBy(() -> profile.replace(ACME, ACME, edit))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("not in the profile");
        }

        @Test
        @DisplayName("a field can only be replaced by a field of the same kind")
        void replaceAcrossKindsRefused() {
            CandidateProfile profile = aProfile().employment(ACME).build();
            Certification cert = Certification.of("CCNA", "Cisco", YearMonth.of(2026, 1));

            assertThatThrownBy(() -> profile.replace(ACME, cert, edit))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("An employment can only be replaced by another employment");
        }

        @Test
        @DisplayName("holds employers, titles and dates, education and certifications")
        void holdsAllStructuredKinds() {
            Education degree = Education.between("State University", "BS Computer Science",
                    YearMonth.of(2021, 8), YearMonth.of(2025, 5));
            Certification cert = Certification.of("CCNA", "Cisco", YearMonth.of(2026, 1));

            CandidateProfile profile = CandidateProfile.empty()
                    .add(ACME, edit).add(degree, edit).add(cert, edit);

            assertThat(profile.employments()).containsExactly(ACME);
            assertThat(profile.education()).containsExactly(degree);
            assertThat(profile.certifications()).containsExactly(cert);
        }
    }

    @Nested
    @Tag("SRS-10")
    @DisplayName("Scenario: imported structured fields arrive as suggestions")
    class Suggestions {

        private final ProfileSuggestion suggestion =
                new ProfileSuggestion(ACME, EvidenceSource.document("resume.pdf"));

        @Test
        @DisplayName("a suggested employer is not in the profile until the user accepts it")
        void suggestionIsNotAddedUntilAccepted() {
            CandidateProfile profile = CandidateProfile.empty();

            assertThat(profile.contains(suggestion.field())).isFalse();

            CandidateProfile accepted = profile.accept(suggestion, edit);

            assertThat(accepted.employments()).containsExactly(ACME);
            assertThat(profile.employments()).isEmpty();
        }

        @Test
        @DisplayName("accepting the same suggestion twice adds it once")
        void acceptingTwiceAddsOnce() {
            CandidateProfile profile = CandidateProfile.empty().accept(suggestion, edit).accept(suggestion, edit);

            assertThat(profile.employments()).containsExactly(ACME);
        }

        @Test
        @DisplayName("a suggestion names where it came from, and that cannot be the user")
        void suggestionComesFromImport() {
            assertThat(suggestion.source().display()).isEqualTo("resume.pdf");
            assertThatThrownBy(() -> new ProfileSuggestion(ACME, EvidenceSource.enteredByUser()))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("Restoring a stored profile")
    class Restoring {

        @Test
        @DisplayName("restore rebuilds the profile with its fields in order")
        void restoreRebuilds() {
            Certification cert = Certification.of("CCNA", "Cisco", YearMonth.of(2026, 1));
            CandidateProfile stored = aProfile().certification(cert).employment(ACME).build();

            CandidateProfile restored = CandidateProfile.restore(stored.fields());

            assertThat(restored).isEqualTo(stored);
            assertThat(restored.fields()).containsExactly(cert, ACME);
        }

        @Test
        @DisplayName("restore drops a field stored twice")
        void restoreDropsDuplicates() {
            assertThat(CandidateProfile.restore(java.util.List.of(ACME, ACME)).employments()).containsExactly(ACME);
        }
    }
}
