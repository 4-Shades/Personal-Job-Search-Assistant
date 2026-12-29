package jobassistant.infra.github;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import jobassistant.app.port.GitHubAccount;
import jobassistant.app.port.GitHubClient;
import jobassistant.app.port.GitHubException;
import jobassistant.app.port.HttpCall;
import jobassistant.app.port.HttpFailureException;
import jobassistant.app.port.HttpGateway;
import jobassistant.app.port.HttpReply;
import jobassistant.app.port.RepositoryDetails;
import jobassistant.app.port.RepositorySummary;

/**
 * GitHub's REST API (version 2022-11-28) through {@link HttpGateway}. Listing uses one request
 * per page of 100; reading a selected repository uses three: metadata, languages and README.
 * Nothing else is requested (SRS-5). A reached rate limit is reported, not retried (SRS-83).
 *
 * <p>With a token, the listing is of the token owner's repositories, private ones included.
 * Without one, it is of the named user's public repositories.
 */
public final class GitHubApiClient implements GitHubClient {

    public static final URI API = URI.create("https://api.github.com");

    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10;
    private static final Pattern FULL_NAME = Pattern.compile("[A-Za-z0-9-]+/[A-Za-z0-9._-]+");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpGateway gateway;
    private final Clock clock;
    private final String base;

    public GitHubApiClient(HttpGateway gateway, Clock clock) {
        this(gateway, clock, API);
    }

    public GitHubApiClient(HttpGateway gateway, Clock clock, URI api) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.base = Objects.requireNonNull(api, "api").toString().replaceAll("/+$", "");
    }

    @Override
    public List<RepositorySummary> listRepositories(GitHubAccount account) {
        Objects.requireNonNull(account, "account");
        List<RepositorySummary> repositories = new ArrayList<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            String path = account.token().isPresent()
                    ? "/user/repos?per_page=" + PAGE_SIZE + "&page=" + page + "&affiliation=owner&sort=full_name"
                    : "/users/" + URLEncoder.encode(account.username(), StandardCharsets.UTF_8) + "/repos?per_page="
                            + PAGE_SIZE + "&page=" + page + "&sort=full_name";
            JsonNode list = json(get(account, path, "application/vnd.github+json",
                    "GitHub has no user named " + account.username()));
            for (JsonNode repository : list) {
                repositories.add(new RepositorySummary(repository.path("full_name").asText(),
                        text(repository.path("description")), repository.path("fork").asBoolean(),
                        repository.path("private").asBoolean()));
            }
            if (list.size() < PAGE_SIZE) {
                break;
            }
        }
        return repositories;
    }

    @Override
    public RepositoryDetails read(GitHubAccount account, String fullName) {
        Objects.requireNonNull(account, "account");
        if (fullName == null || !FULL_NAME.matcher(fullName).matches() || fullName.contains("..")) {
            throw new GitHubException(fullName + " is not a repository name");
        }
        String notFound = "the repository was not found, or the token cannot read it";
        JsonNode repository = json(get(account, "/repos/" + fullName, "application/vnd.github+json", notFound));
        List<String> topics = new ArrayList<>();
        repository.path("topics").forEach(topic -> topics.add(topic.asText()));
        JsonNode languageNode = json(get(account, "/repos/" + fullName + "/languages", "application/vnd.github+json",
                notFound));
        Map<String, Long> languages = new LinkedHashMap<>();
        languageNode.properties().forEach(entry -> languages.put(entry.getKey(), entry.getValue().asLong()));
        Optional<String> readme = readme(account, fullName);
        return new RepositoryDetails(fullName, repository.path("name").asText(fullName),
                text(repository.path("description")), topics, languages, readme);
    }

    private Optional<String> readme(GitHubAccount account, String fullName) {
        HttpReply reply = send(account, "/repos/" + fullName + "/readme", "application/vnd.github.raw+json");
        if (reply.status() == 404) {
            return Optional.empty();
        }
        check(reply, "the repository was not found, or the token cannot read it");
        return Optional.of(reply.body());
    }

    private HttpReply get(GitHubAccount account, String path, String accept, String notFound) {
        HttpReply reply = send(account, path, accept);
        check(reply, notFound);
        return reply;
    }

    private HttpReply send(GitHubAccount account, String path, String accept) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Accept", accept);
        headers.put("X-GitHub-Api-Version", "2022-11-28");
        headers.put("User-Agent", "personal-job-search-assistant");
        account.token().ifPresent(token -> headers.put("Authorization", "Bearer " + token));
        try {
            return gateway.send(HttpCall.get(URI.create(base + path), headers));
        } catch (HttpFailureException e) {
            throw new GitHubException("GitHub cannot be reached. Check the internet connection.", e);
        }
    }

    private void check(HttpReply reply, String notFound) {
        if (reply.isSuccess()) {
            return;
        }
        switch (reply.status()) {
            case 401 -> throw new GitHubException("GitHub refused the token. Check it in Settings.");
            case 403, 429 -> {
                Optional<Duration> wait = rateLimitWait(reply);
                if (wait.isPresent()) {
                    long minutes = Math.max(1, (wait.get().toSeconds() + 59) / 60);
                    throw new GitHubException("GitHub's request limit was reached. Try again in " + minutes
                            + (minutes == 1 ? " minute." : " minutes."));
                }
                throw new GitHubException("GitHub refused the request (HTTP " + reply.status() + ")");
            }
            case 404 -> throw new GitHubException(notFound);
            default -> throw new GitHubException("GitHub answered with HTTP status " + reply.status());
        }
    }

    private Optional<Duration> rateLimitWait(HttpReply reply) {
        Optional<String> retryAfter = reply.header("retry-after");
        if (retryAfter.isPresent()) {
            return parseLong(retryAfter.get()).map(Duration::ofSeconds);
        }
        if (reply.header("x-ratelimit-remaining").filter("0"::equals).isPresent()) {
            return reply.header("x-ratelimit-reset").flatMap(GitHubApiClient::parseLong)
                    .map(reset -> Duration.between(clock.instant(), Instant.ofEpochSecond(reset)));
        }
        return Optional.empty();
    }

    private static Optional<Long> parseLong(String text) {
        try {
            return Optional.of(Long.parseLong(text.strip()));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static JsonNode json(HttpReply reply) {
        try {
            return JSON.readTree(reply.body());
        } catch (JsonProcessingException e) {
            throw new GitHubException("GitHub sent an answer that could not be read", e);
        }
    }

    private static Optional<String> text(JsonNode node) {
        return node.isTextual() && !node.asText().isBlank() ? Optional.of(node.asText()) : Optional.empty();
    }
}
