package jobassistant.ui.github;

import javafx.beans.binding.Bindings;
import javafx.collections.ListChangeListener;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** The GitHub controls: the account in Settings, and the repository picker in the knowledge base. */
public final class GitHubViews {

    private GitHubViews() {
    }

    /** User name, token (never shown back) and their status. */
    public static VBox settings(GitHubSettingsViewModel model) {
        TextField user = new TextField();
        user.setId("githubUser");
        user.textProperty().bindBidirectional(model.username());
        PasswordField token = new PasswordField();
        token.setId("githubToken");
        token.setPromptText("Leave empty to keep the saved token");
        token.textProperty().bindBidirectional(model.token());
        Button save = new Button("Save GitHub account");
        save.setId("saveGitHub");
        save.setOnAction(event -> model.save());
        Button remove = new Button("Remove token");
        remove.setId("removeGitHubToken");
        remove.disableProperty().bind(model.hasToken().not());
        remove.setOnAction(event -> model.removeToken());
        Label status = new Label();
        status.setId("githubStatus");
        status.textProperty().bind(model.status());

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(6);
        grid.addRow(0, new Label("GitHub user name"), user);
        grid.addRow(1, new Label("Token (optional, for private repositories)"), token);
        return new VBox(6, new Label("GitHub"), grid, new HBox(8, save, remove), status,
                new Label("The token is stored only in the encrypted vault. Requests to GitHub carry the token"
                        + " and the names of the repositories you tick, nothing else."));
    }

    /** Load, tick and import. Each repository is a check box, so Tab and Space reach and tick it (SRS-72). */
    public static VBox picker(GitHubImportViewModel model) {
        Button load = new Button("Load my repositories");
        load.setId("loadRepositories");
        load.disableProperty().bind(model.busy());
        load.setOnAction(event -> model.loadRepositories());
        VBox choices = new VBox(4);
        choices.setId("repositoryChoices");
        model.repositories().addListener((ListChangeListener<RepositoryChoice>) change -> {
            choices.getChildren().clear();
            for (int i = 0; i < model.repositories().size(); i++) {
                RepositoryChoice choice = model.repositories().get(i);
                CheckBox box = new CheckBox(choice.label());
                box.setId("repo-" + i);
                box.selectedProperty().bindBidirectional(choice.selected());
                choices.getChildren().add(box);
            }
        });
        ScrollPane scroll = new ScrollPane(choices);
        scroll.setPrefViewportHeight(120);
        scroll.setFitToWidth(true);
        Button importSelected = new Button("Import ticked repositories");
        importSelected.setId("importRepositories");
        importSelected.disableProperty().bind(model.busy().or(Bindings.isEmpty(model.repositories())));
        importSelected.setOnAction(event -> model.importSelected());
        Label message = new Label();
        message.setId("githubMessage");
        message.setWrapText(true);
        message.textProperty().bind(model.message());
        return new VBox(6, load, scroll, new HBox(8, importSelected), message);
    }
}
