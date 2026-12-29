package jobassistant.app.port;

import java.util.Objects;
import java.util.Optional;

/** A repository as listed for the user to choose from. */
public record RepositorySummary(String fullName, Optional<String> description, boolean fork, boolean isPrivate) {

    public RepositorySummary {
        Objects.requireNonNull(fullName, "fullName");
        Objects.requireNonNull(description, "description");
    }
}
