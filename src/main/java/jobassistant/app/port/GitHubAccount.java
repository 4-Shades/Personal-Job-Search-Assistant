package jobassistant.app.port;

import java.util.Objects;
import java.util.Optional;

/** The user's GitHub account. Without a token only public repositories can be read. */
public record GitHubAccount(String username, Optional<String> token) {

    public GitHubAccount {
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(token, "token");
    }

    /** Never shows the token (SRS-85). */
    @Override
    public String toString() {
        return "GitHubAccount[" + username + ", " + (token.isPresent() ? "token saved" : "no token") + "]";
    }
}
