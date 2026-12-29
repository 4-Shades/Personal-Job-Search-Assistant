package jobassistant.ui.knowledge;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;

import jobassistant.app.knowledge.ManageEvidence;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 4: the knowledge base view's logic (SRS-1, SRS-8 to SRS-10). */
@Tag("unit")
@Tag("SRS-1")
@Tag("SRS-8")
@DisplayName("Knowledge base view model")
class EvidenceViewModelTest {

    private final InMemoryEvidenceRepository repository = new InMemoryEvidenceRepository();
    private final EvidenceItem spring = anEvidence().skill("Spring Boot").fromDocument("resume.pdf").inferred().build();
    private final EvidenceItem api = anEvidence().project("Inventory REST API").verified().build();
    private EvidenceViewModel model;

    @BeforeEach
    void create() {
        repository.save(spring);
        repository.save(api);
        model = new EvidenceViewModel(new ManageEvidence(new ImmediateTransactions(), repository));
        model.load();
    }

    private void select(EvidenceItem item) {
        model.selected().set(model.rows().stream().filter(row -> row.item().id().equals(item.id())).findFirst()
                .orElseThrow());
    }

    @Test
    @Tag("SRS-9")
    @DisplayName("every row shows type, text, status and source")
    void rowsShowSourceAndStatus() {
        assertThat(model.rows()).extracting(EvidenceRow::type, EvidenceRow::text, EvidenceRow::status,
                EvidenceRow::source).containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Skill", "Spring Boot", "Inferred", "resume.pdf"),
                        org.assertj.core.groups.Tuple.tuple("Project", "Inventory REST API", "Verified",
                                "Entered by user"));
    }

    @Nested
    @DisplayName("Filtering")
    class Filtering {

        @Test
        @DisplayName("by status shows only the matching items")
        void byStatus() {
            model.statusFilter().set(EvidenceStatus.INFERRED);

            assertThat(model.rows()).extracting(EvidenceRow::text).containsExactly("Spring Boot");
        }

        @Test
        @DisplayName("by type and search text together")
        void byTypeAndText() {
            model.typeFilter().set(EvidenceType.PROJECT);
            model.search().set("rest");

            assertThat(model.rows()).extracting(EvidenceRow::text).containsExactly("Inventory REST API");

            model.search().set("spring");
            assertThat(model.rows()).isEmpty();
        }

        @Test
        @DisplayName("clearing the filters shows everything again")
        void cleared() {
            model.statusFilter().set(EvidenceStatus.INFERRED);
            model.statusFilter().set(null);

            assertThat(model.rows()).hasSize(2);
        }
    }

    @Nested
    @DisplayName("Scenario: adding evidence by hand")
    class Adding {

        @Test
        @DisplayName("the new item is listed as Verified, entered by the user, and the form is cleared")
        void adds() {
            model.newType().set(EvidenceType.PROJECT);
            model.text().set("Built a REST API for inventory tracking");

            model.add();

            assertThat(model.rows()).last().extracting(EvidenceRow::text, EvidenceRow::status, EvidenceRow::source)
                    .containsExactly("Built a REST API for inventory tracking", "Verified", "Entered by user");
            assertThat(model.text().get()).isEmpty();
            assertThat(repository.findAll()).hasSize(3);
        }

        @Test
        @DisplayName("blank text shows the reason and adds nothing")
        void blank() {
            model.text().set(" ");

            model.add();

            assertThat(model.error().get()).isEqualTo("Evidence text must not be blank");
            assertThat(repository.findAll()).hasSize(2);
        }
    }

    @Nested
    @DisplayName("Editing")
    class Editing {

        @Test
        @DisplayName("selecting an item puts its text in the form")
        void selectionFillsForm() {
            select(api);

            assertThat(model.text().get()).isEqualTo("Inventory REST API");
            assertThat(model.newType().get()).isEqualTo(EvidenceType.PROJECT);
        }

        @Test
        @DisplayName("saving changes the stored text and keeps the item selected")
        void saves() {
            select(api);
            model.text().set("Inventory REST API in Spring Boot");

            model.saveChanges();

            assertThat(repository.findById(api.id())).get().extracting(EvidenceItem::text)
                    .isEqualTo("Inventory REST API in Spring Boot");
            assertThat(model.selected().get().text()).isEqualTo("Inventory REST API in Spring Boot");
        }

        @Test
        @DisplayName("save needs a selected item")
        void saveNeedsSelection() {
            assertThat(model.canEdit().get()).isFalse();
            select(api);
            assertThat(model.canEdit().get()).isTrue();
        }
    }

    @Nested
    @Tag("SRS-10")
    @DisplayName("Scenario: confirming an inferred item")
    class Confirming {

        @Test
        @DisplayName("confirm is offered only for an Inferred item, and makes it Verified with the same source")
        void confirms() {
            select(api);
            assertThat(model.canConfirm().get()).isFalse();
            select(spring);
            assertThat(model.canConfirm().get()).isTrue();

            model.confirmSelected();

            assertThat(repository.findById(spring.id())).get().extracting(EvidenceItem::status)
                    .isEqualTo(EvidenceStatus.VERIFIED);
            assertThat(model.selected().get().source()).isEqualTo("resume.pdf");
            assertThat(model.canConfirm().get()).isFalse();
        }
    }

    @Nested
    @DisplayName("Deleting")
    class Deleting {

        @Test
        @DisplayName("asks first, naming the item, and deletes only when confirmed")
        void asksFirst() {
            select(api);

            model.requestDelete();

            assertThat(model.deletePending().get()).isTrue();
            assertThat(model.deletePrompt().get())
                    .isEqualTo("Delete \"Inventory REST API\"? This cannot be undone.");
            assertThat(repository.findAll()).hasSize(2);

            model.confirmDelete();

            assertThat(repository.findById(api.id())).isEmpty();
            assertThat(model.rows()).extracting(EvidenceRow::text).containsExactly("Spring Boot");
            assertThat(model.deletePending().get()).isFalse();
            assertThat(model.selected().get()).isNull();
        }

        @Test
        @DisplayName("keeping the item cancels the delete")
        void cancel() {
            select(api);
            model.requestDelete();

            model.cancelDelete();

            assertThat(model.deletePending().get()).isFalse();
            assertThat(repository.findAll()).hasSize(2);
        }

        @Test
        @DisplayName("with nothing selected, delete does nothing")
        void nothingSelected() {
            model.requestDelete();

            assertThat(model.deletePending().get()).isFalse();
        }
    }
}
