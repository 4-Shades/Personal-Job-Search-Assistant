package jobassistant.infra.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import jobassistant.app.port.GitHubAccount;
import jobassistant.app.port.GitHubException;
import jobassistant.app.port.HttpCall;
import jobassistant.app.port.HttpReply;
import jobassistant.app.port.RepositoryDetails;
import jobassistant.testfixtures.GitHubFixtures;
import jobassistant.testfixtures.RecordingHttpGateway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The GitHub REST adapter against a recording gateway: requests, parsing and errors (SRS-5, SRS-83). */
@Tag("unit")
@Tag("SRS-5")
@DisplayName("GitHub API client")
class GitHubApiClientTest {

    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    private static final GitHubAccount WITH_TOKEN = new GitHubAccount(GitHubFixtures.USER, Optional.of(GitHubFixtures.TOKEN));
    private static final GitHubAccount NO_TOKEN = new GitHubAccount(GitHubFixtures.USER, Optional.empty());

    private final RecordingHttpGateway gateway = GitHubFixtures.account();
    private final GitHubApiClient client = new GitHubApiClient(gateway, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    @DisplayName("sends GitHub's JSON headers and a generic user agent, and the token only when there is one")
    void headers() {
        client.listRepositories(WITH_TOKEN);
        client.listRepositories(NO_TOKEN);

        HttpCall withToken = gateway.calls().get(0);
        assertThat(withToken.headers()).containsEntry("Accept", "application/vnd.github+json")
                .containsEntry("X-GitHub-Api-Version", "2022-11-28")
                .containsEntry("User-Agent", "personal-job-search-assistant")
                .containsEntry("Authorization", "Bearer " + GitHubFixtures.TOKEN);
        assertThat(gateway.calls().get(1).headers()).doesNotContainKey("Authorization");
        assertThat(gateway.calls().get(1).uri().toString()).contains("/users/jreyes-dev/repos");
    }

    @Test
    @DisplayName("reads description, topics, languages largest first, and the README as plain text")
    void readsDetails() {
        RepositoryDetails alpha = client.read(NO_TOKEN, "jreyes-dev/alpha");

        assertThat(alpha.description()).hasValue("Inventory REST API");
        assertThat(alpha.topics()).containsExactly("spring-boot", "rest-api");
        assertThat(alpha.languages().keySet()).containsExactly("Java", "Shell", "Dockerfile");
        assertThat(alpha.readme()).hasValue("# Alpha\nBuilt with Spring Boot.");
        assertThat(gateway.calls()).last().extracting(call -> call.headers().get("Accept"))
                .isEqualTo("application/vnd.github.raw+json");
    }

    @Test
    @DisplayName("a repository without a README has none")
    void noReadme() {
        gateway.reply(GitHubFixtures.API + "/repos/jreyes-dev/gamma/readme", new HttpReply(404, Map.of(), "{}"));

        assertThat(client.read(NO_TOKEN, "jreyes-dev/gamma").readme()).isEmpty();
    }

    @Test
    @DisplayName("follows pages of 100 repositories")
    void pages() {
        String fullPage = IntStream.range(0, 100)
                .mapToObj(i -> "{\"full_name\":\"jreyes-dev/r" + i + "\",\"name\":\"r" + i + "\",\"fork\":false,\"private\":false}")
                .collect(Collectors.joining(",", "[", "]"));
        gateway.json(GitHubFixtures.API + "/users/jreyes-dev/repos?per_page=100&page=1&sort=full_name", fullPage);
        gateway.json(GitHubFixtures.API + "/users/jreyes-dev/repos?per_page=100&page=2&sort=full_name",
                "[{\"full_name\":\"jreyes-dev/last\",\"name\":\"last\",\"fork\":true,\"private\":false}]");

        assertThat(client.listRepositories(NO_TOKEN)).hasSize(101).last()
                .satisfies(last -> assertThat(last.fork()).isTrue());
    }

    @Test
    @DisplayName("a refused token is explained")
    void unauthorized() {
        gateway.reply(GitHubFixtures.API + "/user/repos?per_page=100&page=1&affiliation=owner&sort=full_name",
                new HttpReply(401, Map.of(), "{\"message\":\"Bad credentials\"}"));

        assertThatThrownBy(() -> client.listRepositories(WITH_TOKEN)).isInstanceOf(GitHubException.class)
                .hasMessage("GitHub refused the token. Check it in Settings.");
    }

    @Test
    @Tag("SRS-83")
    @DisplayName("a reached rate limit says when to try again, and nothing is retried")
    void rateLimit() {
        gateway.reply(GitHubFixtures.API + "/users/jreyes-dev/repos?per_page=100&page=1&sort=full_name",
                new HttpReply(403, Map.of("x-ratelimit-remaining", List.of("0"),
                        "x-ratelimit-reset", List.of(String.valueOf(NOW.plusSeconds(25 * 60).getEpochSecond()))), "{}"));

        assertThatThrownBy(() -> client.listRepositories(NO_TOKEN)).isInstanceOf(GitHubException.class)
                .hasMessage("GitHub's request limit was reached. Try again in 25 minutes.");
        assertThat(gateway.calls()).hasSize(1);
    }

    @Test
    @DisplayName("a repository name that is not owner/name is refused without a request")
    void badName() {
        assertThatThrownBy(() -> client.read(NO_TOKEN, "jreyes-dev/../../user")).isInstanceOf(GitHubException.class)
                .hasMessage("jreyes-dev/../../user is not a repository name");
        assertThat(gateway.calls()).isEmpty();
    }
}
