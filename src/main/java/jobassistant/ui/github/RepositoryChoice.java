package jobassistant.ui.github;

import java.util.Objects;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import jobassistant.app.port.RepositorySummary;

/** A repository the user can tick for import. Unticked at first: nothing is read unless chosen (SRS-5). */
public record RepositoryChoice(RepositorySummary repository, BooleanProperty selected, String label) {

    public RepositoryChoice {
        Objects.requireNonNull(repository, "repository");
        Objects.requireNonNull(selected, "selected");
        Objects.requireNonNull(label, "label");
    }

    public static RepositoryChoice of(RepositorySummary repository) {
        String marks = (repository.isPrivate() ? " (private)" : "") + (repository.fork() ? " (fork)" : "");
        String label = repository.fullName() + marks + repository.description().map(text -> ": " + text).orElse("");
        return new RepositoryChoice(repository, new SimpleBooleanProperty(), label);
    }
}
