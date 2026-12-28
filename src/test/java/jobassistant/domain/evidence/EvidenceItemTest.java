package jobassistant.domain.evidence;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jobassistant.domain.UserEdit;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** TDD.md test list 6.11. BDD.md section 4. */
@Tag("unit")
@Tag("SRS-9")
@DisplayName("Evidence item")
class EvidenceItemTest {

    private final UserEdit edit = UserEditFixture.token();

    @Nested
    @Tag("SRS-10")
    @DisplayName("Scenario: importing a document produces Inferred evidence")
    class Derived {

        @Test
        @DisplayName("an item derived from a document starts Inferred and records the file as its source")
        void importedItemStartsInferred() {
            EvidenceItem item = EvidenceItem.derived(
                    EvidenceType.SKILL, "Spring Boot", EvidenceSource.document("resume.pdf"));

            assertThat(item.status()).isEqualTo(EvidenceStatus.INFERRED);
            assertThat(item.isVerified()).isFalse();
            assertThat(item.source().display()).isEqualTo("resume.pdf");
        }

        @Test
        @DisplayName("an item derived from a repository starts Inferred and records the repository")
        void repositoryItemStartsInferred() {
            EvidenceItem item = EvidenceItem.derived(
                    EvidenceType.PROJECT, "Inventory REST API", EvidenceSource.repository("alpha"));

            assertThat(item.status()).isEqualTo(EvidenceStatus.INFERRED);
            assertThat(item.source().display()).isEqualTo("GitHub repository alpha");
        }

        @Test
        @DisplayName("a derived item cannot name the user as its source")
        void derivedItemCannotClaimUserSource() {
            assertThatThrownBy(() -> EvidenceItem.derived(
                    EvidenceType.SKILL, "Docker", EvidenceSource.enteredByUser()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Derived evidence needs a document or repository as its source");
        }
    }

    @Nested
    @Tag("SRS-8")
    @DisplayName("Scenario: adding evidence by hand")
    class EnteredByHand {

        @Test
        @DisplayName("an item entered by hand starts Verified with source \"Entered by user\" (A12)")
        void enteredItemStartsVerified() {
            EvidenceItem item = EvidenceItem.enteredByUser(
                    EvidenceType.PROJECT, "Built a REST API for inventory tracking", edit);

            assertThat(item.status()).isEqualTo(EvidenceStatus.VERIFIED);
            assertThat(item.source().display()).isEqualTo("Entered by user");
        }

        @ParameterizedTest(name = "{0}")
        @DisplayName("every evidence type in SRS-8 can be entered")
        @EnumSource(EvidenceType.class)
        void everyTypeCanBeEntered(EvidenceType type) {
            EvidenceItem item = EvidenceItem.enteredByUser(type, "Some fact", edit);

            assertThat(item.type()).isEqualTo(type);
        }

        @Test
        @DisplayName("SRS-8 types are education, experience, projects, skills and certifications")
        void typesMatchSrs() {
            assertThat(EvidenceType.values()).containsExactly(
                    EvidenceType.EDUCATION, EvidenceType.EXPERIENCE, EvidenceType.PROJECT,
                    EvidenceType.SKILL, EvidenceType.CERTIFICATION);
        }

        @Test
        @DisplayName("an item cannot be entered without a user edit")
        void requiresUserEdit() {
            assertThatThrownBy(() -> EvidenceItem.enteredByUser(EvidenceType.SKILL, "Docker", null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @Tag("SRS-10")
    @DisplayName("Scenario: confirming an inferred item")
    class Confirming {

        @Test
        @DisplayName("confirming makes the item Verified and keeps its source and identity")
        void confirmingMakesVerifiedAndKeepsSource() {
            EvidenceItem inferred = anEvidence().inferred().skill("Spring Boot").fromDocument("resume.pdf").build();

            EvidenceItem confirmed = inferred.confirm(edit);

            assertThat(confirmed.status()).isEqualTo(EvidenceStatus.VERIFIED);
            assertThat(confirmed.source()).isEqualTo(EvidenceSource.document("resume.pdf"));
            assertThat(confirmed.id()).isEqualTo(inferred.id());
            assertThat(confirmed.text()).isEqualTo("Spring Boot");
        }

        @Test
        @DisplayName("confirming does not change the original item")
        void confirmingReturnsNewValue() {
            EvidenceItem inferred = anEvidence().inferred().skill("Spring Boot").build();

            inferred.confirm(edit);

            assertThat(inferred.status()).isEqualTo(EvidenceStatus.INFERRED);
        }

        @Test
        @DisplayName("confirming a Verified item changes nothing")
        void confirmingVerifiedIsNoChange() {
            EvidenceItem verified = anEvidence().verified().skill("Docker").build();

            assertThat(verified.confirm(edit)).isEqualTo(verified);
        }

        @Test
        @DisplayName("an item cannot be confirmed without a user edit")
        void requiresUserEdit() {
            EvidenceItem inferred = anEvidence().inferred().skill("Docker").build();

            assertThatThrownBy(() -> inferred.confirm(null)).isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @Tag("SRS-8")
    @DisplayName("Editing")
    class Editing {

        @Test
        @DisplayName("editing the text keeps the identity, source and status")
        void editKeepsIdentitySourceAndStatus() {
            EvidenceItem verified = anEvidence().verified().skill("Postgres").build();

            EvidenceItem edited = verified.withText("PostgreSQL 15", edit);

            assertThat(edited.text()).isEqualTo("PostgreSQL 15");
            assertThat(edited.id()).isEqualTo(verified.id());
            assertThat(edited.source()).isEqualTo(verified.source());
            assertThat(edited.status()).isEqualTo(EvidenceStatus.VERIFIED);
        }

        @Test
        @DisplayName("editing an Inferred item does not confirm it")
        void editDoesNotConfirm() {
            EvidenceItem inferred = anEvidence().inferred().skill("Postgres").build();

            assertThat(inferred.withText("PostgreSQL", edit).status()).isEqualTo(EvidenceStatus.INFERRED);
        }

        @Test
        @DisplayName("text is trimmed")
        void textIsTrimmed() {
            EvidenceItem item = EvidenceItem.enteredByUser(EvidenceType.SKILL, "  Docker \n", edit);

            assertThat(item.text()).isEqualTo("Docker");
        }

        @ParameterizedTest(name = "rejects \"{0}\"")
        @DisplayName("blank text is rejected")
        @ValueSource(strings = {"", "   ", "\n\t"})
        void blankTextRejected(String text) {
            assertThatThrownBy(() -> EvidenceItem.enteredByUser(EvidenceType.SKILL, text, edit))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Evidence text must not be blank");
        }

        @Test
        @DisplayName("two items with the same text are different items")
        void identityIsNotText() {
            EvidenceItem first = EvidenceItem.enteredByUser(EvidenceType.SKILL, "Docker", edit);
            EvidenceItem second = EvidenceItem.enteredByUser(EvidenceType.SKILL, "Docker", edit);

            assertThat(first.id()).isNotEqualTo(second.id());
            assertThat(first).isNotEqualTo(second);
        }
    }

    @Nested
    @DisplayName("Restoring a stored item")
    class Restoring {

        @Test
        @DisplayName("restore rebuilds an item with its stored identity, source and status")
        void restoreRebuilds() {
            EvidenceItem stored = anEvidence().inferred().skill("Docker").fromDocument("cv.docx").build();

            EvidenceItem restored = EvidenceItem.restore(
                    stored.id(), stored.type(), stored.text(), stored.source(), stored.status());

            assertThat(restored).isEqualTo(stored);
        }

        @Test
        @DisplayName("restore still refuses an item entered by the user that is not Verified (A12)")
        void restoreKeepsRules() {
            assertThatThrownBy(() -> EvidenceItem.restore(EvidenceId.random(), EvidenceType.SKILL, "Docker",
                    EvidenceSource.enteredByUser(), EvidenceStatus.INFERRED))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Evidence entered by the user is always Verified");
        }
    }
}
