package jobassistant.app.knowledge;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 4: adding, editing, confirming and deleting evidence by hand. */
@Tag("usecase")
@Tag("SRS-8")
@DisplayName("Manage evidence")
class ManageEvidenceTest {

    private final InMemoryEvidenceRepository repository = new InMemoryEvidenceRepository();
    private final ManageEvidence manage = new ManageEvidence(new ImmediateTransactions(), repository);

    @Nested
    @Tag("SRS-9")
    @DisplayName("Scenario: adding evidence by hand")
    class Adding {

        @Test
        @DisplayName("the item is saved with source \"Entered by user\" and status Verified")
        void addsVerifiedUserItem() {
            EvidenceItem added = manage.add(EvidenceType.PROJECT, "Built a REST API for inventory tracking",
                    UserEditFixture.token());

            assertThat(repository.findAll()).containsExactly(added);
            assertThat(added.source()).isEqualTo(EvidenceSource.enteredByUser());
            assertThat(added.status()).isEqualTo(EvidenceStatus.VERIFIED);
        }

        @Test
        @DisplayName("blank text is refused and nothing is saved")
        void blankRefused() {
            assertThatThrownBy(() -> manage.add(EvidenceType.SKILL, "  ", UserEditFixture.token()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Evidence text must not be blank");
            assertThat(repository.findAll()).isEmpty();
        }
    }

    @Nested
    @Tag("SRS-10")
    @DisplayName("Scenario: confirming an inferred item")
    class Confirming {

        @Test
        @DisplayName("its status is Verified and its source is still the document")
        void confirms() {
            EvidenceItem inferred = anEvidence().skill("Spring Boot").fromDocument("resume.pdf").inferred().build();
            repository.save(inferred);

            EvidenceItem confirmed = manage.confirm(inferred.id(), UserEditFixture.token());

            assertThat(confirmed.status()).isEqualTo(EvidenceStatus.VERIFIED);
            assertThat(confirmed.source()).isEqualTo(EvidenceSource.document("resume.pdf"));
            assertThat(repository.findById(inferred.id())).hasValue(confirmed);
        }
    }

    @Nested
    @DisplayName("Editing")
    class Editing {

        @Test
        @DisplayName("changes the text and keeps identity, source and status")
        void editsText() {
            EvidenceItem item = anEvidence().skill("Postgres").verified().build();
            repository.save(item);

            EvidenceItem edited = manage.changeText(item.id(), "PostgreSQL 15", UserEditFixture.token());

            assertThat(edited.id()).isEqualTo(item.id());
            assertThat(edited.text()).isEqualTo("PostgreSQL 15");
            assertThat(repository.findById(item.id())).hasValue(edited);
        }

        @Test
        @DisplayName("editing an Inferred item does not confirm it")
        void editKeepsInferred() {
            EvidenceItem item = anEvidence().skill("Postgres").fromDocument("resume.pdf").inferred().build();
            repository.save(item);

            assertThat(manage.changeText(item.id(), "PostgreSQL", UserEditFixture.token()).status())
                    .isEqualTo(EvidenceStatus.INFERRED);
        }

        @Test
        @DisplayName("an item that no longer exists is reported")
        void missingItem() {
            assertThatThrownBy(() -> manage.changeText(EvidenceId.random(), "text", UserEditFixture.token()))
                    .isInstanceOf(EvidenceNotFoundException.class)
                    .hasMessage("This evidence item no longer exists");
        }
    }

    @Nested
    @DisplayName("Deleting")
    class Deleting {

        @Test
        @DisplayName("removes the item from the store")
        void deletes() {
            EvidenceItem item = anEvidence().skill("COBOL").verified().build();
            repository.save(item);

            manage.delete(item.id(), UserEditFixture.token());

            assertThat(repository.findAll()).isEmpty();
        }
    }

    @Test
    @DisplayName("all items are listed in the order they were added")
    void listsAll() {
        EvidenceItem first = manage.add(EvidenceType.SKILL, "Java", UserEditFixture.token());
        EvidenceItem second = manage.add(EvidenceType.SKILL, "SQL", UserEditFixture.token());

        assertThat(manage.all()).containsExactly(first, second);
    }
}
