package jobassistant.testfixtures;

import java.util.List;
import java.util.Map;
import jobassistant.app.port.HttpReply;

/**
 * A made-up GitHub account, "jreyes-dev", with repositories alpha, beta and gamma (BDD.md
 * section 4). Answers are shaped like GitHub's REST API.
 */
public final class GitHubFixtures {

    public static final String API = "https://api.github.com";
    public static final String USER = "jreyes-dev";
    public static final String TOKEN = "ghp_SyntheticTokenForTests0000000000000000";

    private GitHubFixtures() {
    }

    /** All three repositories, readable with or without the token. */
    public static RecordingHttpGateway account() {
        RecordingHttpGateway gateway = new RecordingHttpGateway();
        String list = "[" + summary("alpha", "Inventory REST API", false) + ","
                + summary("beta", "Private notes", true) + ","
                + summary("gamma", null, false) + "]";
        gateway.json(API + "/user/repos?per_page=100&page=1&affiliation=owner&sort=full_name", list);
        gateway.json(API + "/users/" + USER + "/repos?per_page=100&page=1&sort=full_name", list);
        repository(gateway, "alpha", "\"Inventory REST API\"", "[\"spring-boot\",\"rest-api\"]",
                "{\"Java\":90000,\"Dockerfile\":1500,\"Shell\":8500}", "# Alpha\nBuilt with Spring Boot.");
        repository(gateway, "beta", "\"Private notes\"", "[]", "{\"Markdown\":100}", "secret beta readme");
        repository(gateway, "gamma", "null", "[]", "{\"Kotlin\":4000}",
                "# Gamma\n\n[![build](https://example.com/badge.svg)](https://example.com)\n\n"
                        + "A **budget tracker** for Android, written in [Kotlin](https://kotlinlang.org).\n");
        return gateway;
    }

    private static String summary(String name, String description, boolean isPrivate) {
        return "{\"full_name\":\"" + USER + "/" + name + "\",\"name\":\"" + name + "\",\"description\":"
                + (description == null ? "null" : "\"" + description + "\"") + ",\"fork\":false,\"private\":"
                + isPrivate + "}";
    }

    private static void repository(RecordingHttpGateway gateway, String name, String description, String topics,
            String languages, String readme) {
        String base = API + "/repos/" + USER + "/" + name;
        gateway.json(base, "{\"full_name\":\"" + USER + "/" + name + "\",\"name\":\"" + name + "\",\"description\":"
                + description + ",\"topics\":" + topics + ",\"html_url\":\"https://github.com/" + USER + "/" + name
                + "\"}");
        gateway.json(base + "/languages", languages);
        gateway.reply(base + "/readme", new HttpReply(200, Map.of("content-type", List.of("text/plain")), readme));
    }
}
