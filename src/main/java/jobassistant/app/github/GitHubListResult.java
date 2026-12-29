package jobassistant.app.github;

import java.util.List;
import java.util.Objects;
import jobassistant.app.port.RepositorySummary;

/** The repositories to choose from, or why they could not be listed. */
public sealed interface GitHubListResult {

    record Listed(List<RepositorySummary> repositories) implements GitHubListResult {

        public Listed {
            repositories = List.copyOf(repositories);
        }
    }

    record Failed(String reason) implements GitHubListResult {

        public Failed {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
