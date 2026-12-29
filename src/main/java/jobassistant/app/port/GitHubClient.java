package jobassistant.app.port;

import java.util.List;

/** GitHub's REST API, through {@link HttpGateway}. */
public interface GitHubClient {

    /** The account's repositories, for the user to choose from. One listing request per page. */
    List<RepositorySummary> listRepositories(GitHubAccount account);

    /** Reads one repository the user selected: metadata, languages and README. */
    RepositoryDetails read(GitHubAccount account, String fullName);
}
