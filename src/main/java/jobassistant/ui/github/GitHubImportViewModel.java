package jobassistant.ui.github;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import jobassistant.app.github.GitHubImportResult;
import jobassistant.app.github.GitHubListResult;
import jobassistant.app.github.ImportRepositories;
import jobassistant.ui.Async;

/** Choosing GitHub repositories and importing the ticked ones (SRS-5). Network calls run in the background. */
public final class GitHubImportViewModel {

    private final ImportRepositories importer;
    private final Executor background;
    private final Executor fx;
    private final Runnable onImported;
    private final ObservableList<RepositoryChoice> repositories = FXCollections.observableArrayList();
    private final BooleanProperty busy = new SimpleBooleanProperty();
    private final StringProperty message = new SimpleStringProperty("");

    /** @param onImported runs on the JavaFX thread after items were added */
    public GitHubImportViewModel(ImportRepositories importer, Executor background, Executor fx, Runnable onImported) {
        this.importer = Objects.requireNonNull(importer, "importer");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.onImported = Objects.requireNonNull(onImported, "onImported");
    }

    public ObservableList<RepositoryChoice> repositories() {
        return repositories;
    }

    public BooleanProperty busy() {
        return busy;
    }

    public StringProperty message() {
        return message;
    }

    public void loadRepositories() {
        busy.set(true);
        message.set("Loading repositories...");
        Async.run(background, fx, importer::list, result -> {
            busy.set(false);
            switch (result) {
                case GitHubListResult.Listed listed -> {
                    repositories.setAll(listed.repositories().stream().map(RepositoryChoice::of).toList());
                    message.set(listed.repositories().isEmpty() ? "No repositories were found"
                            : "Tick the repositories to import. Only those will be read.");
                }
                case GitHubListResult.Failed failed -> message.set(failed.reason());
            }
        }, failure -> {
            busy.set(false);
            message.set("Loading failed: " + failure.getMessage());
        });
    }

    public void importSelected() {
        List<String> names = repositories.stream().filter(choice -> choice.selected().get())
                .map(choice -> choice.repository().fullName()).toList();
        if (names.isEmpty()) {
            message.set("Tick at least one repository");
            return;
        }
        busy.set(true);
        message.set("Importing...");
        Async.run(background, fx, () -> importer.importSelected(names), result -> {
            busy.set(false);
            switch (result) {
                case GitHubImportResult.Imported imported -> {
                    message.set(describe(imported));
                    if (!imported.added().isEmpty()) {
                        onImported.run();
                    }
                }
                case GitHubImportResult.Failed failed -> message.set(failed.reason());
            }
        }, failure -> {
            busy.set(false);
            message.set("The import failed: " + failure.getMessage());
        });
    }

    private static String describe(GitHubImportResult.Imported result) {
        StringBuilder text = new StringBuilder();
        int added = result.added().size();
        int read = result.repositoriesRead();
        if (added > 0) {
            text.append("Imported ").append(count(added, "item")).append(" from ").append(count(read, "repository"))
                    .append(" as Inferred. Review them and confirm the ones that are true.");
        } else if (read > 0) {
            text.append("Nothing new: the knowledge base already has everything from ")
                    .append(count(read, "repository")).append('.');
        }
        if (added > 0 && result.alreadyPresent() > 0) {
            text.append(' ').append(count(result.alreadyPresent(), "item")).append(' ')
                    .append(result.alreadyPresent() == 1 ? "was" : "were").append(" already there.");
        }
        for (String failure : result.failures()) {
            text.append(text.isEmpty() ? "" : " ").append("Not read: ").append(failure).append('.');
        }
        return text.toString();
    }

    private static String count(int n, String noun) {
        String plural = noun.endsWith("y") ? noun.substring(0, noun.length() - 1) + "ies" : noun + "s";
        return n + " " + (n == 1 ? noun : plural);
    }
}
