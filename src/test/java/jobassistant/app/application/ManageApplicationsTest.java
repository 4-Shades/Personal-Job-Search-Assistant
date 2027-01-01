package jobassistant.app.application;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import jobassistant.app.application.ManageApplications.Prepared;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.ApplicationStatus;
import jobassistant.domain.application.EarlierApplication;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.PackagedDocument;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.UnsupportedClaimsException;
import jobassistant.domain.job.Job;
import jobassistant.testfixtures.ApplicationsFixture;
import jobassistant.testfixtures.UserApprovalFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** BDD.md section 9: prepare, change and approve an application. */
@Tag("unit")
@Tag("SRS-45")
@DisplayName("Manage applications")
class ManageApplicationsTest {

    private final ApplicationsFixture given = new ApplicationsFixture();
    private final ManageApplications manage = given.manage;

    private ApplicationEntry prepared(Job job) {
        return manage.prepare(job.id()).entry();
    }

    private static PackageId id(ApplicationEntry entry) {
        return entry.application().id();
    }

    private static ApplicationPackage content(ApplicationEntry entry) {
        return entry.application().content();
    }

    private ApprovalOutcome approve(ApplicationEntry entry, List<EarlierApplication> acknowledged) {
        return manage.approve(content(entry), UserApprovalFixture.token(), acknowledged);
    }

    @Nested
    @DisplayName("preparing")
    class Prepare {

        @Test
        @DisplayName("Scenario: a package is assembled from the newest resume and letter, the contact details and the job's page")
        void assembled() {
            DocumentVersion newest = given.saveResume(given.backend, "Built the REST API");

            Prepared prepared = manage.prepare(given.backend.id());

            assertThat(prepared.isNew()).isTrue();
            assertThat(prepared.entry().status()).isEqualTo(ApplicationStatus.PREPARING);
            ApplicationPackage content = content(prepared.entry());
            assertThat(content.documents()).extracting(PackagedDocument::version)
                    .containsExactly(newest.id(), given.letter.id());
            assertThat(new String(content.documents().getFirst().content(), StandardCharsets.UTF_8))
                    .contains("Built the REST API");
            assertThat(content.fields()).containsExactlyInAnyOrderEntriesOf(Map.of("Full name", "Juan Dela Cruz",
                    "Email", "juan@example.com", "Location", "Manila"));
            assertThat(content.destination()).hasValue(URI.create("https://jobs.example.com/apply/1"));
        }

        @Test
        @DisplayName("a job can have no cover letter, but not no resume")
        void missingDocuments() {
            Job empty = aJob().build();
            given.vault.jobs().save(empty);

            assertThat(content(prepared(given.tester)).documents()).hasSize(1);
            assertThatThrownBy(() -> prepared(empty)).isInstanceOf(NoResumeException.class);
        }

        @Test
        @Tag("SRS-39")
        @DisplayName("a document whose evidence was deleted is not packaged")
        void unsupported() {
            given.vault.evidence().delete(given.api.id());

            assertThatThrownBy(() -> prepared(given.backend)).isInstanceOf(UnsupportedClaimsException.class);
            assertThat(manage.all()).isEmpty();
        }

        @Test
        @DisplayName("an application that is not sent yet is shown again instead of a second one")
        void onlyOneOpen() {
            ApplicationEntry first = prepared(given.backend);

            Prepared again = manage.prepare(given.backend.id());

            assertThat(again.isNew()).isFalse();
            assertThat(id(again.entry())).isEqualTo(id(first));
            assertThat(manage.all()).hasSize(1);
        }

        @ParameterizedTest
        @ValueSource(strings = {"file:///C:/Windows/System32/calc.exe", "ms-settings:privacy", "mailto:jobs@example.com"})
        @DisplayName("an address that is not a web page is not kept as the page to apply on")
        void onlyWebPages(String address) {
            Job job = aJob().title("Clerk").url(address).build();
            given.vault.jobs().save(job);
            given.saveResume(job, "Built a REST API");

            assertThat(content(prepared(job)).destination()).isEmpty();
        }
    }

    @Nested
    @Tag("SRS-46")
    @Tag("SRS-47")
    @Tag("V4")
    @DisplayName("approving")
    class Approve {

        @Test
        @DisplayName("Scenario: approval authorizes exactly one package")
        void exactlyOne() {
            ApplicationEntry first = prepared(given.backend);
            ApplicationEntry second = prepared(given.tester);

            assertThat(approve(first, List.of())).isInstanceOf(ApprovalOutcome.Approved.class);

            assertThat(given.stored(id(first)).status()).isEqualTo(ApplicationStatus.READY);
            assertThat(given.stored(id(second)).status()).isEqualTo(ApplicationStatus.PREPARING);
        }

        @Test
        @DisplayName("Scenario: setting, adding or removing a field voids the approval, also when it is changed back")
        void fields() {
            PackageId id = id(given.approved(prepared(given.backend)));

            assertThat(manage.setField(id, " Location ", " Cebu ").status()).isEqualTo(ApplicationStatus.PREPARING);
            assertThat(content(given.stored(id)).fields()).containsEntry("Location", "Cebu");
            assertThat(manage.setField(id, "Location", "Manila").status()).isEqualTo(ApplicationStatus.PREPARING);
            given.approved(given.stored(id));
            assertThat(manage.setField(id, "Expected salary", "40000").status()).isEqualTo(ApplicationStatus.PREPARING);
            given.approved(given.stored(id));
            assertThat(manage.removeField(id, "Expected salary").status()).isEqualTo(ApplicationStatus.PREPARING);
        }

        @Test
        @DisplayName("setting the value a field already has changes nothing")
        void sameValue() {
            PackageId id = id(given.approved(prepared(given.backend)));

            assertThat(manage.setField(id, "Location", "Manila").status()).isEqualTo(ApplicationStatus.READY);
        }

        @Test
        @DisplayName("Scenario: replacing a document voids the approval")
        void document() {
            PackageId id = id(given.approved(prepared(given.backend)));
            DocumentVersion newer = given.saveResume(given.backend, "Built the REST API");
            assertThat(given.stored(id).status()).as("a newer version alone changes nothing")
                    .isEqualTo(ApplicationStatus.READY);

            ApplicationEntry changed = manage.useDocument(id, newer);

            assertThat(changed.status()).isEqualTo(ApplicationStatus.PREPARING);
            assertThat(content(changed).documents()).extracting(PackagedDocument::version)
                    .containsExactly(newer.id(), given.letter.id());
        }

        @Test
        @DisplayName("a document of another job is refused")
        void otherJobsDocument() {
            PackageId id = id(prepared(given.tester));

            assertThatThrownBy(() -> manage.useDocument(id, given.resume)).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("only what the user was shown can be approved")
        void changedSinceShown() {
            ApplicationEntry shown = prepared(given.backend);
            manage.setField(id(shown), "Location", "Cebu");

            assertThatThrownBy(() -> approve(shown, List.of())).isInstanceOf(IllegalStateException.class);
            assertThat(given.stored(id(shown)).status()).isEqualTo(ApplicationStatus.PREPARING);
        }

        @Test
        @Tag("SRS-39")
        @DisplayName("a claim that lost its evidence after preparing stops the approval")
        void evidenceDeleted() {
            ApplicationEntry entry = prepared(given.backend);
            given.vault.evidence().delete(given.api.id());

            assertThatThrownBy(() -> approve(entry, List.of())).isInstanceOf(UnsupportedClaimsException.class);
            assertThat(given.gate.isApproved(content(entry))).isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "  "})
        @DisplayName("a field needs a name and a value")
        void blank(String blank) {
            PackageId id = id(prepared(given.backend));

            assertThatThrownBy(() -> manage.setField(id, blank, "x")).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> manage.setField(id, "Notice period", blank))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @Tag("SRS-51")
    @DisplayName("applying twice")
    class Twice {

        private void applied(Job job) {
            PackageId id = id(given.approved(prepared(job)));
            given.apply.markApplied(id);
            given.clock.advance(Duration.ofDays(3));
        }

        private Job sameElsewhere() {
            Job same = aJob().title(" backend  developer").company("ACME CORP").source("Example RSS", "9")
                    .url("https://other.example/9").build();
            given.vault.jobs().save(same);
            given.saveResume(same, "Built a REST API");
            return same;
        }

        @Test
        @DisplayName("Scenario: a warning with the date of the earlier application comes before the approval")
        void warned() {
            applied(given.backend);
            ApplicationEntry second = prepared(sameElsewhere());

            ApprovalOutcome outcome = approve(second, List.of());

            EarlierApplication earlier = new EarlierApplication("Acme Corp", "Backend Developer",
                    ApplicationsFixture.NOW);
            assertThat(outcome).isEqualTo(new ApprovalOutcome.AppliedBefore(List.of(earlier)));
            assertThat(given.stored(id(second)).status()).isEqualTo(ApplicationStatus.PREPARING);

            assertThat(approve(second, List.of(earlier))).isInstanceOf(ApprovalOutcome.Approved.class);
        }

        @Test
        @DisplayName("a second application for the same job is warned about, even if it states no company")
        void sameJob() {
            Job nameless = aJob().title(null).company(null).build();
            given.vault.jobs().save(nameless);
            given.saveResume(nameless, "Built a REST API");
            applied(nameless);

            assertThat(approve(prepared(nameless), List.of())).isInstanceOf(ApprovalOutcome.AppliedBefore.class);
        }

        @Test
        @DisplayName("another position, or an application that was not sent, gives no warning")
        void noWarning() {
            given.approved(prepared(given.backend));
            assertThat(approve(prepared(sameElsewhere()), List.of())).as("not sent")
                    .isInstanceOf(ApprovalOutcome.Approved.class);
            applied(given.backend);

            assertThat(approve(prepared(given.tester), List.of())).isInstanceOf(ApprovalOutcome.Approved.class);
        }
    }
}
