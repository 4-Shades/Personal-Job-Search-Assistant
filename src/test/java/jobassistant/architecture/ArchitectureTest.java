package jobassistant.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import jobassistant.app.application.ApplyManually;
import jobassistant.app.application.SubmitApplication;
import jobassistant.app.port.SubmissionChannel;
import jobassistant.architecture.violations.ImporterThatForgesUserEdits;
import jobassistant.architecture.violations.RepositoryOutsidePersistence;
import jobassistant.architecture.violations.SchedulerThatForgesApprovals;
import jobassistant.domain.UserApproval;
import jobassistant.domain.UserEdit;
import jobassistant.domain.application.Approval;
import jobassistant.domain.application.ApprovalGate;
import jobassistant.domain.application.Approvals;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Rules the compiler cannot enforce without modules. Each rule is also run against a class
 * that breaks it, so a rule that silently matches nothing would fail here.
 */
@Tag("unit")
@DisplayName("Architecture")
class ArchitectureTest {

    private static final String UI = "jobassistant.ui..";

    /** SRS-12, SRS-10: only a user action in the interface can create a user edit. */
    static final ArchRule ONLY_UI_CREATES_USER_EDITS = noClasses()
            .that().resideOutsideOfPackage(UI)
            .should().accessTargetWhere(Targets.USER_EDIT_FACTORY)
            .because("only a user action in the interface may change evidence or the profile (SRS-10, SRS-12)");

    /** A token kept in a field could be reused later by a scheduler or importer. */
    static final ArchRule NO_STORED_USER_EDITS = noFields()
            .should().haveRawType(UserEdit.class)
            .because("a user edit is for one action and must not be kept for later use");

    /** SRS-46, V4: a scheduled or headless run has no way to approve. */
    static final ArchRule ONLY_UI_CREATES_APPROVALS = noClasses()
            .that().resideOutsideOfPackage(UI)
            .should().accessTargetWhere(Targets.USER_APPROVAL_FACTORY)
            .because("only the user may approve an application (SRS-46)");

    static final ArchRule NO_STORED_APPROVAL_TOKENS = noFields()
            .should().haveRawType(UserApproval.class)
            .because("an approval token is for one package and must not be kept for another");

    /** SRS-46, V4: every path to an employer goes through the approval gate. */
    static final ArchRule ONLY_THE_USE_CASE_SUBMITS = noClasses()
            .that().doNotHaveFullyQualifiedName(SubmitApplication.class.getName())
            .should().accessTargetWhere(Targets.SUBMIT)
            .because("only SubmitApplication checks the approval before sending (SRS-46)");

    /** SRS-46: an approval cannot be stored without the token the gate asks for. */
    static final ArchRule ONLY_THE_GATE_STORES_APPROVALS = noClasses()
            .that().doNotHaveFullyQualifiedName(ApprovalGate.class.getName())
            .should().accessTargetWhere(Targets.SAVE_APPROVAL)
            .because("only the approval gate asks for the user's token (SRS-46)");

    /** SRS-46, V4: workflows, the scheduler and the headless run have nothing to do with applications. */
    static final ArchRule ONLY_THE_INTERFACE_HANDLES_APPLICATIONS = classes()
            .that().resideInAPackage("jobassistant.app.application..")
            .should().onlyHaveDependentClassesThat().resideInAnyPackage("jobassistant.app.application..", UI)
            .because("nothing that runs on its own may prepare, approve or send an application (SRS-46)");

    /** domain/package-info.java: the domain depends on nothing outside the JDK. */
    static final ArchRule DOMAIN_IS_PURE = classes()
            .that().resideInAPackage("jobassistant.domain..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "jobassistant.domain..")
            .because("the domain holds the rules SRS-92 requires to be tested without infrastructure");

    /** SRS-10, SRS-12: rebuilding a stored item with its saved status is for the repositories only. */
    static final ArchRule ONLY_PERSISTENCE_RESTORES = noClasses()
            .that().resideOutsideOfPackage("jobassistant.infra.persistence..")
            .should().accessTargetWhere(Targets.RESTORE)
            .because("restore could otherwise create Verified evidence or profile fields without the user");

    /** app/package-info.java: use cases and ports depend on the domain only. */
    static final ArchRule APP_DEPENDS_ON_DOMAIN = classes()
            .that().resideInAPackage("jobassistant.app..")
            .should().onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "jobassistant.app..", "jobassistant.domain..")
            .because("use cases are tested with fakes for every port (TDD.md section 3)");

    /** SRS-25, V5: model output can only become the job's analysis; the use case can reach nothing else. */
    static final ArchRule ANALYSIS_REACHES_NO_OTHER_USE_CASE = classes()
            .that().resideInAPackage("jobassistant.app.analysis..")
            .should().onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "jobassistant.app.analysis..", "jobassistant.app.port..",
                    "jobassistant.domain..")
            .because("text planted in a job description must not be able to approve, submit or start anything");

    /** SRS-25, V5: drafting can match evidence and save versions, but not approve, submit or change evidence. */
    static final ArchRule DRAFTING_REACHES_NO_OTHER_USE_CASE = classes()
            .that().resideInAPackage("jobassistant.app.document..")
            .should().onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "jobassistant.app.document..", "jobassistant.app.matching..",
                    "jobassistant.app.port..", "jobassistant.domain..")
            .because("what the model writes can only become a draft");

    /** SRS-88: fetched content is shown in plain text controls, never rendered as HTML. */
    static final ArchRule NO_HTML_RENDERING = noClasses()
            .that().resideInAPackage("jobassistant..")
            .should().dependOnClassesThat().resideInAnyPackage("javafx.scene.web..", "javax.swing..")
            .because("a control that renders HTML could run what a listing contains");

    /** SRS-62: a headless run starts no JavaFX, and has no way to act as the user. */
    static final ArchRule ONLY_UI_USES_JAVAFX = noClasses()
            .that().resideInAnyPackage("jobassistant.headless..", "jobassistant.wiring..", "jobassistant.app..",
                    "jobassistant.infra..")
            .should().dependOnClassesThat().resideInAnyPackage("javafx..", UI)
            .because("the headless run must not start the interface or reach its approvals");

    private static JavaClasses production;

    @BeforeAll
    static void importProductionClasses() {
        production = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("jobassistant");
    }

    @Nested
    @DisplayName("Production code")
    class Production {

        @Test
        @Tag("SRS-12")
        @Tag("SRS-10")
        @DisplayName("only the interface creates user edits")
        void onlyUiCreatesUserEdits() {
            ONLY_UI_CREATES_USER_EDITS.check(production);
        }

        @Test
        @Tag("SRS-12")
        @DisplayName("no class keeps a user edit in a field")
        void noStoredUserEdits() {
            NO_STORED_USER_EDITS.check(production);
        }

        @Test
        @Tag("SRS-46")
        @Tag("V4")
        @DisplayName("only the interface approves, no class keeps the token, and only the use case submits")
        void approvals() {
            ONLY_UI_CREATES_APPROVALS.check(production);
            NO_STORED_APPROVAL_TOKENS.check(production);
            ONLY_THE_USE_CASE_SUBMITS.check(production);
            ONLY_THE_GATE_STORES_APPROVALS.check(production);
            ONLY_THE_INTERFACE_HANDLES_APPLICATIONS.check(production);
        }

        @Test
        @DisplayName("the domain depends only on the JDK")
        void domainIsPure() {
            DOMAIN_IS_PURE.check(production);
        }

        @Test
        @Tag("SRS-10")
        @Tag("SRS-12")
        @DisplayName("only the repositories restore stored evidence and profiles")
        void onlyPersistenceRestores() {
            ONLY_PERSISTENCE_RESTORES.check(production);
        }

        @Test
        @Tag("SRS-25")
        @Tag("V5")
        @DisplayName("job analysis and drafting cannot reach another use case")
        void analysisReachesNoOtherUseCase() {
            ANALYSIS_REACHES_NO_OTHER_USE_CASE.check(production);
            DRAFTING_REACHES_NO_OTHER_USE_CASE.check(production);
        }

        @Test
        @Tag("SRS-62")
        @DisplayName("the headless run reaches neither JavaFX nor the interface")
        void headlessHasNoInterface() {
            ONLY_UI_USES_JAVAFX.check(production);
        }

        @Test
        @Tag("SRS-88")
        @DisplayName("nothing renders HTML")
        void nothingRendersHtml() {
            NO_HTML_RENDERING.check(production);
        }

        @Test
        @DisplayName("the application layer depends only on the domain and the JDK")
        void appDependsOnDomain() {
            APP_DEPENDS_ON_DOMAIN.check(production);
        }
    }

    @Nested
    @DisplayName("The rules catch a class that breaks them")
    class RulesBite {

        private final JavaClasses violating =
                new ClassFileImporter().importClasses(ImporterThatForgesUserEdits.class, UserEdit.class);

        @Test
        @DisplayName("a direct call and a method reference to the factory are both caught")
        void creationOutsideUiIsCaught() {
            var result = ONLY_UI_CREATES_USER_EDITS.evaluate(violating);

            assertThat(result.hasViolation()).isTrue();
            assertThat(result.getFailureReport().getDetails())
                    .anyMatch(line -> line.contains("ImporterThatForgesUserEdits.forge()"))
                    .anyMatch(line -> line.contains("ImporterThatForgesUserEdits.forgeLater()"));
        }

        @Test
        @DisplayName("restoring outside persistence is caught, for evidence and for the profile")
        void restoreOutsidePersistenceIsCaught() {
            var result = ONLY_PERSISTENCE_RESTORES.evaluate(new ClassFileImporter()
                    .importClasses(RepositoryOutsidePersistence.class));

            assertThat(result.getFailureReport().getDetails())
                    .anyMatch(line -> line.contains("forgeVerified()"))
                    .anyMatch(line -> line.contains("forgeProfile()"));
        }

        @Test
        @DisplayName("a scheduler that approves, keeps the token or goes past the gate is caught")
        void forgedApprovalIsCaught() {
            JavaClasses scheduler = new ClassFileImporter().importClasses(SchedulerThatForgesApprovals.class,
                    UserApproval.class, SubmissionChannel.class, Approvals.class, Approval.class, ApplyManually.class);

            assertThat(ONLY_UI_CREATES_APPROVALS.evaluate(scheduler).getFailureReport().getDetails())
                    .anyMatch(line -> line.contains("SchedulerThatForgesApprovals.forge()"))
                    .anyMatch(line -> line.contains("SchedulerThatForgesApprovals.forgeLater()"));
            assertThat(NO_STORED_APPROVAL_TOKENS.evaluate(scheduler).hasViolation()).isTrue();
            assertThat(ONLY_THE_USE_CASE_SUBMITS.evaluate(scheduler).getFailureReport().getDetails())
                    .anyMatch(line -> line.contains("sendPastTheGate"));
            assertThat(ONLY_THE_GATE_STORES_APPROVALS.evaluate(scheduler).getFailureReport().getDetails())
                    .anyMatch(line -> line.contains("storePastTheGate"));
            assertThat(ONLY_PERSISTENCE_RESTORES.evaluate(scheduler).getFailureReport().getDetails())
                    .anyMatch(line -> line.contains("storePastTheGate"));
            assertThat(ONLY_THE_INTERFACE_HANDLES_APPLICATIONS.evaluate(scheduler).getFailureReport().getDetails())
                    .anyMatch(line -> line.contains("useTheUseCase"));
        }

        @Test
        @DisplayName("a stored user edit is caught")
        void storedUserEditIsCaught() {
            assertThat(NO_STORED_USER_EDITS.evaluate(violating).hasViolation()).isTrue();
        }
    }
}
