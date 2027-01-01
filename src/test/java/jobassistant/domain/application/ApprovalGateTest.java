package jobassistant.domain.application;

import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.PackageBuilder.aPackage;
import static jobassistant.testfixtures.PackageBuilder.document;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.job.JobId;
import jobassistant.testfixtures.InMemoryApprovals;
import jobassistant.testfixtures.UserApprovalFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 9 and TDD.md test list 6.5: an approval covers exactly what was approved. */
@Tag("unit")
@Tag("SRS-46")
@Tag("SRS-92")
@Tag("V4")
@DisplayName("Approval gate")
class ApprovalGateTest {

    private static final Instant NOW = Instant.parse("2027-01-15T08:00:00Z");

    private final ApprovalGate gate = new ApprovalGate(new InMemoryApprovals(), Clock.fixed(NOW, ZoneOffset.UTC));
    private final ApplicationPackage prepared = aPackage().field("expectedSalary", "40000").build();

    private void approve(ApplicationPackage application) {
        gate.approve(application, UserApprovalFixture.token());
    }

    @Test
    @DisplayName("a new package is not approved")
    void newPackage() {
        assertThat(gate.isApproved(prepared)).isFalse();
        assertThat(gate.approvalOf(prepared)).isEmpty();
        assertThatThrownBy(() -> gate.requireApproved(prepared)).isInstanceOf(NotApprovedException.class);
    }

    @Test
    @DisplayName("approving records the time and the package hash")
    void records() {
        approve(prepared);

        assertThat(gate.approvalOf(prepared)).hasValueSatisfying(approval -> {
            assertThat(approval.approvedAt()).isEqualTo(NOW);
            assertThat(approval.hash()).isEqualTo(prepared.hash());
            assertThat(approval.application()).isEqualTo(prepared.id());
        });
    }

    @Test
    @DisplayName("without the user's token nothing is approved")
    void needsToken() {
        assertThatThrownBy(() -> gate.approve(prepared, null)).isInstanceOf(NullPointerException.class);
        assertThat(gate.isApproved(prepared)).isFalse();
    }

    @Test
    @DisplayName("Scenario: approving one package does not approve another, even with the same content")
    void exactlyOne() {
        ApplicationPackage other = ApplicationPackage.prepare(PackageId.random(), prepared.job(),
                prepared.destination(), prepared.documents(), prepared.fields());

        approve(prepared);

        assertThat(gate.isApproved(other)).isFalse();
    }

    @Nested
    @Tag("SRS-47")
    @DisplayName("a change after approval voids it")
    class Changes {

        @Test
        @DisplayName("Scenario: a changed field value, until the changed package is approved again")
        void changeAfterApprovalVoidsIt() {
            approve(prepared);

            ApplicationPackage edited = prepared.withField("expectedSalary", "45000");
            assertThat(gate.isApproved(edited)).isFalse();
            approve(edited);

            assertThat(gate.isApproved(edited)).isTrue();
            assertThat(gate.isApproved(prepared)).as("the earlier approval is replaced").isFalse();
        }

        @Test
        @DisplayName("Scenario: a newer document version, even with the same bytes")
        void document_() {
            approve(prepared);

            assertThat(gate.isApproved(prepared.withDocument(document(DocumentKind.RESUME, "Other text")))).isFalse();
            assertThat(gate.isApproved(prepared.withDocument(document(DocumentKind.RESUME, "Synthetic resume")))).isFalse();
        }

        @Test
        @DisplayName("an added or removed field, and another destination")
        void others() {
            approve(prepared);

            assertThat(gate.isApproved(prepared.withField("notice", "30 days"))).isFalse();
            assertThat(gate.isApproved(prepared.withoutField("expectedSalary"))).isFalse();
            assertThat(gate.isApproved(prepared.withDestination(URI.create("https://other.example/apply")))).isFalse();
        }

        @Test
        @DisplayName("changing a value and changing it back still needs approval again")
        void changedBack() {
            approve(prepared);

            assertThat(gate.isApproved(prepared.withField("expectedSalary", "1").withField("expectedSalary", "40000")))
                    .isFalse();
        }

        @Test
        @DisplayName("setting the same value is not a change")
        void sameValue() {
            approve(prepared);

            assertThat(gate.isApproved(prepared.withField("expectedSalary", "40000"))).isTrue();
        }

        @Test
        @DisplayName("the bytes cannot be changed behind the approval")
        void bytesAreCopied() {
            byte[] bytes = {1, 2, 3};
            PackagedDocument resume = new PackagedDocument(DocumentKind.RESUME, DocumentVersionId.random(), bytes);
            ApplicationPackage application = prepared.withDocument(resume);
            approve(application);

            bytes[0] = 9;
            resume.content()[0] = 9;

            assertThat(resume.content()).containsExactly(1, 2, 3);
            assertThat(gate.isApproved(application)).isTrue();
        }
    }

    @Test
    @DisplayName("moving text between a field's name and value, or between fields, changes the hash")
    void hashIsUnambiguous() {
        PackageId id = PackageId.random();
        JobId job = JobId.random();

        assertThat(List.of(Map.of("ab", "c"), Map.of("a", "bc"), Map.of("a", "b", "c", ""), Map.of("abc", "")))
                .extracting(fields -> ApplicationPackage.prepare(id, job, Optional.empty(), List.of(), fields).hash())
                .doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("a package holds at most one document of each kind")
    void oneOfEachKind() {
        assertThatIllegalArgumentException().isThrownBy(() -> ApplicationPackage.prepare(PackageId.random(),
                JobId.random(), Optional.empty(), List.of(document(DocumentKind.RESUME, "a"), document(DocumentKind.RESUME, "b")),
                Map.of()));
    }

    @Nested
    @Tag("SRS-51")
    @DisplayName("applying twice")
    class Twice {

        private final EarlierApplication earlier = new EarlierApplication("Acme Corp", "Backend Developer", NOW);

        @Test
        @DisplayName("Scenario: an earlier application for the same company and position is found, with its date")
        void warns() {
            assertThat(EarlierApplication.sameAs(aJob().company(" ACME  corp").title("backend developer").build(),
                    List.of(earlier))).containsExactly(earlier);
        }

        @Test
        @DisplayName("another company or position, or a job that does not state them, gives no warning")
        void noWarning() {
            assertThat(EarlierApplication.sameAs(aJob().company("Other Co").title("Backend Developer").build(),
                    List.of(earlier))).isEmpty();
            assertThat(EarlierApplication.sameAs(aJob().company("Acme Corp").title("QA Engineer").build(),
                    List.of(earlier))).isEmpty();
            assertThat(EarlierApplication.sameAs(aJob().company(null).title("Backend Developer").build(),
                    List.of(earlier))).isEmpty();
        }
    }
}
