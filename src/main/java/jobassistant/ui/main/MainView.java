package jobassistant.ui.main;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import jobassistant.ui.FilePicker;
import jobassistant.ui.SavePicker;
import jobassistant.ui.application.ApplicationsView;
import jobassistant.ui.automation.AutomationView;
import jobassistant.ui.document.DocumentsView;
import jobassistant.ui.github.GitHubViews;
import jobassistant.ui.jobs.JobsView;
import jobassistant.ui.knowledge.EvidenceView;
import jobassistant.ui.matching.WeightsView;
import jobassistant.ui.notifications.NotificationsView;
import jobassistant.ui.profile.ProfileView;
import jobassistant.ui.setup.OllamaCheckView;

/** The main window: the Ollama banner on top, then one tab per view (SRS-1). */
public final class MainView {

    private final BorderPane root = new BorderPane();

    public MainView(MainViewModel model, FilePicker importPicker, SavePicker savePicker) {
        VBox banner = OllamaCheckView.status(model.ollama(), "banner");
        // Always shown, so the user can see that Ollama is ready too; the colour says which.
        banner.styleProperty().bind(Bindings.when(model.ollama().ready())
                .then("-fx-background-color: #dff6dd;")
                .otherwise("-fx-background-color: #fff4ce;"));

        Label folder = new Label(model.folderText());
        folder.setId("vaultFolder");
        VBox settings = new VBox(10, folder, new Label("Ollama"),
                OllamaCheckView.settings(model.ollama(), "settings", "Save and check"),
                new WeightsView(model.weights()).root(),
                GitHubViews.settings(model.githubSettings()),
                NotificationsView.settings(model.notifications()));
        settings.setPadding(new Insets(12));

        Tab applications = tab("applicationsTab", "Applications",
                new ApplicationsView(model.applications(), savePicker).root());
        // Jobs may have been merged and documents saved since it was last shown.
        applications.selectedProperty().addListener((observable, was, shown) -> {
            if (shown) {
                model.applications().load();
            }
        });
        TabPane tabs = new TabPane(
                tab("knowledgeTab", "Knowledge base", new EvidenceView(model.evidence(), model.importer(), importPicker,
                        GitHubViews.picker(model.githubImport())).root()),
                tab("profileTab", "Profile", new ProfileView(model.profile()).root()),
                tab("jobsTab", "Jobs", new JobsView(model.jobs(), model.sources()).root()),
                tab("documentsTab", "Documents", new DocumentsView(model.documents(), savePicker).root()),
                applications,
                tab("settingsTab", "Settings", scrolling(settings)),
                tab("automationTab", "Automation", new AutomationView(model.automation()).root()));
        tabs.setId("mainTabs");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        root.setTop(new VBox(banner, AutomationView.notice(model.automation(),
                () -> tabs.getSelectionModel().selectLast())));
        root.setCenter(tabs);
    }

    public Parent root() {
        return root;
    }

    private static ScrollPane scrolling(Parent content) {
        ScrollPane pane = new ScrollPane(content);
        pane.setFitToWidth(true);
        pane.setFocusTraversable(false);
        return pane;
    }

    private static Tab tab(String id, String title, Parent content) {
        Tab tab = new Tab(title, content);
        tab.setId(id);
        return tab;
    }
}
