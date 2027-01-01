package jobassistant.ui.application;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;
import jobassistant.domain.application.SubmissionAttempt.State;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.job.Job;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.testfixtures.ApplicationsFixture;
import jobassistant.ui.document.VersionRow;
import jobassistant.ui.jobs.JobRow;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("unit")
@Tag("SRS-1")
@DisplayName("Applications view model")
class ApplicationsViewModelTest {

    private final ApplicationsFixture given = new ApplicationsFixture();
    private final SimpleObjectProperty<JobRow> job = new SimpleObjectProperty<>();
    private final ApplicationsViewModel model = model(Runnable::run);

    @TempDir
    Path folder;

    private ApplicationsViewModel model(Executor background) {
        return new ApplicationsViewModel(given.manage, given.apply, job, background, Runnable::run,
                ApplicationsFixture.MANILA);
    }

    private void prepare(Job chosen) {
        job.set(new JobRow(chosen, List.of(), ApplicationsFixture.MANILA, Optional.empty()));
        model.prepare();
    }

    private void set(String field, String value) {
        model.fieldName().set(field);
        model.fieldValue().set(value);
        model.setField();
    }

    private String message() {
        return model.message().get();
    }

    @Test
    @Tag("SRS-45")
    @DisplayName("preparing needs a job, runs in the background and shows what the application sends")
    void prepares() {
        Deque<Runnable> waiting = new ArrayDeque<>();
        ApplicationsViewModel slow = model(waiting::add);
        assertThat(slow.canPrepare().get()).isFalse();
        assertThat(slow.jobText().get()).isEqualTo("Select a job in the Jobs tab first.");
        job.set(new JobRow(given.backend, List.of(), ApplicationsFixture.MANILA, Optional.empty()));
        assertThat(slow.jobText().get()).isEqualTo("Backend Developer at Acme Corp");

        slow.prepare();
        slow.prepare();
        assertThat(waiting).hasSize(1);
        waiting.remove().run();

        assertThat(slow.applications()).singleElement().satisfies(row -> {
            assertThat(row.position()).isEqualTo("Backend Developer");
            assertThat(row.status()).isEqualTo("Preparing");
            assertThat(row.date()).isEqualTo("2027-01-15 16:00");
        });
        assertThat(slow.statusText().get()).isEqualTo("Preparing: not approved as it is now");
        assertThat(slow.documentsText().get()).isEqualTo("Resume, version 1; Cover letter, version 1");
        assertThat(slow.pageText().get()).isEqualTo("Application page: https://jobs.example.com/apply/1");
        assertThat(slow.fields()).containsExactly(new FieldRow("Email", "juan@example.com"),
                new FieldRow("Full name", "Juan Dela Cruz"), new FieldRow("Location", "Manila"));
        assertThat(slow.canApprove().get()).isTrue();
        assertThat(slow.canOpenPage().get()).isFalse();
        assertThat(slow.canApply().get()).isFalse();
    }

    @Test
    @Tag("SRS-46")
    @Tag("SRS-47")
    @Tag("SRS-48")
    @Tag("SRS-50")
    @Tag("V4")
    @DisplayName("prepare, approve, edit, approve again, open the page and mark it applied")
    void wholeWay() {
        prepare(given.backend);
        model.approve();
        assertThat(model.statusText().get()).isEqualTo("Ready: approved on 2027-01-15 16:00");
        assertThat(model.canApprove().get()).isFalse();
        assertThat(model.canApply().get()).isTrue();

        set("Expected salary", "40000");
        assertThat(message()).isEqualTo("Set \"Expected salary\". The approval no longer counts. Approve the"
                + " application again.");
        assertThat(model.canApply().get()).isFalse();
        model.markApplied();
        model.openPage();
        assertThat(given.desktop.pages).isEmpty();

        model.approve();
        model.openPage();
        assertThat(given.desktop.pages).containsExactly(URI.create("https://jobs.example.com/apply/1"));
        assertThat(message()).startsWith("Opened jobs.example.com in your browser.");
        model.markApplied();

        assertThat(model.statusText().get()).isEqualTo("Applied on 2027-01-15 16:00");
        assertThat(model.canEdit().get()).isFalse();
        assertThat(model.canApprove().get()).isFalse();
        assertThat(model.canApply().get()).isFalse();
        assertThat(given.logged(model.selected().get().id())).containsExactly(State.SENT);
    }

    @Test
    @Tag("SRS-51")
    @DisplayName("Scenario: applying twice shows the earlier date, and the user can cancel or go on")
    void twice() {
        prepare(given.backend);
        model.approve();
        model.markApplied();
        prepare(given.backend);
        assertThat(model.applications()).hasSize(2);

        model.approve();
        assertThat(model.warning().get()).isEqualTo("You already applied for this position: Backend Developer at Acme"
                + " Corp on 2027-01-15 16:00. Do you want to approve another application?");
        assertThat(model.canApprove().get()).isFalse();
        model.cancelApproval();
        assertThat(model.warning().get()).isEmpty();
        assertThat(message()).isEqualTo("Not approved.");
        model.approveAnyway();
        assertThat(model.canApply().get()).as("nothing to go on with after Cancel").isFalse();

        model.approve();
        model.approveAnyway();
        assertThat(model.canApply().get()).isTrue();
        assertThat(model.warning().get()).isEmpty();
    }

    @Test
    @Tag("SRS-51")
    @DisplayName("a warning belongs to the application it was shown for, as it was then")
    void warningIsNotCarriedOver() {
        prepare(given.backend);
        model.approve();
        model.markApplied();
        prepare(given.backend);
        model.approve();
        model.load();
        assertThat(model.warning().get()).as("coming back to the tab").isNotEmpty();

        set("Location", "Cebu");
        assertThat(model.warning().get()).isEmpty();
        model.approve();
        model.selected().set(model.applications().getLast());
        assertThat(model.warning().get()).isEmpty();
    }

    @Test
    @DisplayName("a typed value that is not in the application yet stops the approval, not a chosen one")
    void unsetValue() {
        prepare(given.backend);
        model.choose(model.fields().getLast());
        model.fieldValue().set("Cebu");
        model.approve();
        assertThat(message()).startsWith("You typed a value that is not in the application.");
        assertThat(model.canApply().get()).isFalse();

        model.setField();
        model.approve();

        assertThat(model.canApply().get()).isTrue();
        assertThat(model.selected().get().content().fields()).containsEntry("Location", "Cebu");
    }

    @Test
    @DisplayName("typed text stays when the tab is shown again, and is cleared for another application")
    void typedText() {
        prepare(given.backend);
        prepare(given.tester);
        model.fieldName().set("Notice period");
        // A table selects another row for a moment while its list is replaced.
        ListChangeListener<ApplicationRow> table = change -> model.selected().set(model.applications().getLast());
        model.applications().addListener(table);
        model.load();
        model.applications().removeListener(table);
        assertThat(model.fieldName().get()).isEqualTo("Notice period");
        assertThat(model.selected().get().position()).isEqualTo("Tester");

        model.selected().set(model.applications().getLast());

        assertThat(model.fieldName().get()).isEmpty();
    }

    @Test
    @DisplayName("a field is removed by its name, and an empty or unknown one is explained")
    void fields() {
        prepare(given.backend);
        set("", "x");
        assertThat(message()).isEqualTo("Enter a field name.");
        model.fieldName().set("Unknown");
        model.removeField();
        assertThat(message()).isEqualTo("Choose the field to remove.");

        model.choose(new FieldRow("Location", "Manila"));
        model.removeField();

        assertThat(model.fields()).extracting(FieldRow::name).containsExactly("Email", "Full name");
        assertThat(model.fieldName().get()).isEmpty();
    }

    @Test
    @Tag("SRS-47")
    @DisplayName("a newer resume can be put in the package, which voids the approval")
    void replacesDocument() {
        prepare(given.backend);
        model.approve();
        given.saveResume(given.backend, "Built the REST API");
        model.load();
        assertThat(model.canApply().get()).isTrue();
        assertThat(model.versions()).extracting(VersionRow::label).contains("Resume, version 2, 2027-01-15 16:00")
                .hasSize(3);

        use("Resume, version 2");

        assertThat(model.documentsText().get()).isEqualTo("Resume, version 2; Cover letter, version 1");
        assertThat(model.canApply().get()).isFalse();
        assertThat(message()).endsWith("Approve the application again.");
    }

    private void use(String version) {
        model.versionToUse().set(model.versions().stream().filter(row -> row.label().startsWith(version)).findFirst()
                .orElseThrow());
        model.useDocument();
    }

    @Test
    @Tag("SRS-47")
    @DisplayName("the same version put in again has the contact details of now, and needs approval again")
    void renewsContactDetails() {
        prepare(given.backend);
        model.approve();
        given.vault.profile().saveContact(new ContactDetails("Juan Dela Cruz", "new@example.com", "", ""));

        use("Resume, version 1");

        assertThat(new String(model.selected().get().content().documents().getFirst().content(),
                StandardCharsets.UTF_8)).contains("new@example.com");
        assertThat(model.canApply().get()).isFalse();
    }

    @Test
    @DisplayName("the saved file is byte for byte what was approved, also after the contact details changed")
    void savesFile() throws IOException {
        prepare(given.backend);
        given.vault.profile().saveContact(ContactDetails.none());
        Path file = folder.resolve("resume.docx");
        assertThat(model.suggestedName(DocumentKind.RESUME)).hasValue("Resume - Backend Developer at Acme Corp.docx");

        model.saveDocument(DocumentKind.RESUME, file);

        assertThat(Files.readAllBytes(file))
                .isEqualTo(model.selected().get().content().documents().getFirst().content());
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).contains("Juan Dela Cruz");
        assertThat(message()).isEqualTo("Saved to " + file + ".");
        model.saveDocument(DocumentKind.RESUME, folder.resolve("missing").resolve("resume.docx"));
        assertThat(message()).startsWith("The file could not be written.");
    }

    @Test
    @DisplayName("what stands in the way is explained: no resume, lost evidence, no letter, no page, no browser")
    void explains() {
        Job bare = aJob().title("Clerk").company(null).build();
        given.vault.jobs().save(bare);
        prepare(bare);
        assertThat(message()).isEqualTo("There is no resume for this job yet. Generate one in the Documents tab first.");
        given.saveResume(bare, "Built a REST API");
        model.prepare();
        assertThat(model.documentsText().get()).isEqualTo("Resume, version 1; no cover letter");
        assertThat(model.suggestedName(DocumentKind.COVER_LETTER)).isEmpty();
        assertThat(model.pageText().get()).startsWith("The job states no page to apply on.");
        model.approve();
        assertThat(model.canApply().get()).isTrue();
        assertThat(model.canOpenPage().get()).isFalse();

        prepare(given.tester);
        model.approve();
        given.desktop.refuse = "The browser could not be opened.";
        model.openPage();
        assertThat(message()).isEqualTo("The browser could not be opened.");

        prepare(given.backend);
        given.vault.evidence().delete(given.api.id());
        model.approve();
        assertThat(message()).startsWith("The documents cannot be sent as they are.").contains("Built a REST API")
                .doesNotContain("exported");
        assertThat(model.canApply().get()).isFalse();
        assertThat(model.busy().get()).isFalse();
    }
}
