package jobassistant.ui;

import static jobassistant.testfixtures.DocumentBuilder.aResume;
import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.PackagedDocument;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.document.Section;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.profile.Employment;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.StubOllamaHealth;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/**
 * SRS-72 for every main view at once: each enabled control gets the focus from Tab alone, and none
 * keeps it. What the controls then do by keyboard is in the flow test of each view.
 */
@Tag("ui")
@Tag("SRS-1")
@Tag("SRS-72")
@ExtendWith(ApplicationExtension.class)
@DisplayName("Keyboard reach")
class KeyboardReachFlowTest {

    private static final int MAX_TABS = 150;

    @TempDir
    Path root;

    private Stage stage;

    @Start
    void start(Stage stage) {
        this.stage = stage;
    }

    @AfterEach
    void closeWindow(FxRobot robot) {
        robot.interact(stage::close);
    }

    @Test
    @DisplayName("every enabled control of every main view is reached with Tab, and Tab always moves on")
    void everyControl(FxRobot robot) {
        Path data = root.resolve("data");
        try (VaultSession session = new H2Vaults(VaultFixture.settings()).create(data,
                VaultFixture.PASSPHRASE.toCharArray())) {
            session.transactions().run(() -> fill(session));
        }
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(data);
        robot.interact(() -> new JobAssistantApp().start(stage, TestWiring.in(root, StubOllamaHealth.ready())));
        waitForFxEvents();
        Keys.tabTo(robot, stage, "#unlockPassphrase");
        robot.write(VaultFixture.PASSPHRASE).type(KeyCode.ENTER);
        waitForFxEvents();

        TabPane tabs = robot.lookup("#mainTabs").queryAs(TabPane.class);
        assertThat(tabs.getTabs()).extracting(Tab::getText)
                .containsExactly("Knowledge base", "Profile", "Jobs", "Documents", "Applications", "Settings", "Automation");
        for (Tab tab : tabs.getTabs()) {
            robot.interact(() -> {
                tabs.getSelectionModel().select(tab);
                tabs.requestFocus();
            });
            waitForFxEvents();
            robot.interact(() -> selectFirst(tab.getContent()));
            waitForFxEvents();
            Set<Node> expected = new LinkedHashSet<>();
            robot.interact(() -> collect(tab.getContent(), expected));
            assertThat(expected).as(tab.getText()).hasSizeGreaterThan(3);
            expected.removeAll(walk(robot, tabs));
            assertThat(expected).as("not reached in " + tab.getText()).isEmpty();
        }
    }

    /** Presses Tab until the focus is back on the tabs. */
    private Set<Node> walk(FxRobot robot, TabPane tabs) {
        robot.interact(tabs::requestFocus);
        Set<Node> reached = new LinkedHashSet<>();
        for (int i = 0; i < MAX_TABS; i++) {
            Node before = stage.getScene().getFocusOwner();
            robot.type(KeyCode.TAB);
            Node focused = stage.getScene().getFocusOwner();
            assertThat(focused).as("Tab moves on").isNotSameAs(before);
            if (focused == tabs) {
                return reached;
            }
            reached.add(focused);
        }
        throw new AssertionError("Tab did not come back in " + MAX_TABS + " presses");
    }

    /** Enabled, visible controls; not the parts another control is made of. */
    private static void collect(Node node, Set<Node> controls) {
        if (!node.isVisible() || node.isDisabled()) {
            return;
        }
        if (node instanceof Control && !(node instanceof ScrollPane) && node.isFocusTraversable()) {
            controls.add(node);
            return;
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collect(child, controls));
        }
    }

    /** Selects a row in each table and list, so the actions for a selection are enabled. */
    private static void selectFirst(Node node) {
        for (Node table : List.copyOf(node.lookupAll(".table-view"))) {
            ((TableView<?>) table).getSelectionModel().selectLast();
        }
        for (Node list : List.copyOf(node.lookupAll(".list-view"))) {
            if (list instanceof ListView<?> view) {
                view.getSelectionModel().selectFirst();
            }
        }
    }

    private static void fill(VaultSession session) {
        EvidenceItem java = anEvidence().skill("Java").build();
        Employment acme = Employment.ongoing("Acme Corp", "Developer", YearMonth.of(2025, 6));
        Job job = aJob().build().withRequirements(
                List.of(JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java")), AnalysisState.ANALYZED);
        session.evidence().save(java);
        session.evidence().save(anEvidence().inferred().skill("Python").build());
        session.profile().save(aProfile().employment(acme).build());
        session.jobs().save(job);
        DocumentVersion resume = new DocumentVersion(DocumentVersionId.random(), job.id(), 1,
                aResume().field(acme).claim(Section.SKILLS, "Java", java).build(), Instant.EPOCH);
        session.documentVersions().add(resume);
        session.applications().save(new Application(ApplicationPackage.prepare(PackageId.random(), job.id(),
                Optional.empty(), List.of(new PackagedDocument(DocumentKind.RESUME, resume.id(), new byte[] {1})),
                Map.of("Email", "juan@example.com")), Instant.EPOCH, Optional.empty()));
    }
}
