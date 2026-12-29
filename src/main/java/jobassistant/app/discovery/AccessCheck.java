package jobassistant.app.discovery;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import jobassistant.app.port.HttpReply;

/**
 * Reads a reply for access controls before any listing is read (SRS-16, SRS-83): redirects,
 * logins, CAPTCHAs, refusals and requests to slow down. Nothing here answers or works around them.
 */
final class AccessCheck {

    /** What the reply means for discovery. */
    sealed interface Verdict {
        record Readable() implements Verdict { }
        record Redirect(URI target) implements Verdict { }
        record Login() implements Verdict { }
        record Captcha() implements Verdict { }
        record Refused(int status) implements Verdict { }
        record SlowDown(Instant until) implements Verdict { }
        record Error(int status) implements Verdict { }
    }

    static final Duration DEFAULT_PAUSE = Duration.ofSeconds(60);
    static final Duration MAX_PAUSE = Duration.ofHours(24);

    private static final Set<String> LOGIN_SEGMENTS = Set.of("login", "log-in", "logon", "signin", "sign-in",
            "sign_in", "auth", "authenticate", "authorize", "sso", "oauth", "oauth2", "session", "sessions", "saml");
    private static final Set<String> LOGIN_HOST_PREFIXES = Set.of("login.", "auth.", "sso.", "signin.", "accounts.");
    private static final Pattern PASSWORD_FIELD = Pattern.compile("<input[^>]*type\\s*=\\s*[\"']?password",
            Pattern.CASE_INSENSITIVE);
    private static final String[] CHALLENGE_MARKERS = {"g-recaptcha", "recaptcha/api", "h-captcha", "hcaptcha.com",
        "cf-turnstile", "challenges.cloudflare.com", "cf-chl-", "<title>just a moment", "captcha-delivery",
        "px-captcha", "arkoselabs"};

    private AccessCheck() {
    }

    static Verdict classify(HttpReply reply, URI current, Instant now) {
        int status = reply.status();
        String body = reply.body();
        if (status >= 300 && status < 400 && status != 304) {
            Optional<String> location = reply.header("Location");
            if (location.isEmpty()) {
                return new Verdict.Error(status);
            }
            try {
                return new Verdict.Redirect(current.resolve(location.get().strip()));
            } catch (IllegalArgumentException e) {
                return new Verdict.Error(status);
            }
        }
        if (status == 401 || status == 407) {
            return new Verdict.Login();
        }
        if (hasChallenge(body)) {
            return new Verdict.Captcha();
        }
        if (status == 429 || (status == 503 && reply.header("Retry-After").isPresent())) {
            return new Verdict.SlowDown(now.plus(pause(reply.header("Retry-After"), now)));
        }
        if (status == 403) {
            return new Verdict.Refused(status);
        }
        if (status < 200 || status >= 300) {
            return new Verdict.Error(status);
        }
        if (PASSWORD_FIELD.matcher(body).find()) {
            return new Verdict.Login();
        }
        return new Verdict.Readable();
    }

    /** A redirect target that is a sign-in page, by its host or a path segment. */
    static boolean isLoginPage(URI target) {
        String host = target.getHost() == null ? "" : target.getHost().toLowerCase(Locale.ROOT);
        if (LOGIN_HOST_PREFIXES.stream().anyMatch(host::startsWith)) {
            return true;
        }
        String path = target.getPath() == null ? "" : target.getPath().toLowerCase(Locale.ROOT);
        for (String segment : path.split("/")) {
            String name = segment.contains(".") ? segment.substring(0, segment.indexOf('.')) : segment;
            if (LOGIN_SEGMENTS.contains(name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasChallenge(String body) {
        String lower = body.toLowerCase(Locale.ROOT);
        for (String marker : CHALLENGE_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    /** Retry-After as seconds or an HTTP date; 60 seconds if missing or unreadable; at most a day. */
    private static Duration pause(Optional<String> retryAfter, Instant now) {
        Duration pause = DEFAULT_PAUSE;
        if (retryAfter.isPresent()) {
            String value = retryAfter.get().strip();
            try {
                pause = Duration.ofSeconds(Long.parseLong(value));
            } catch (NumberFormatException notSeconds) {
                try {
                    pause = Duration.between(now, ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME));
                } catch (DateTimeParseException notDate) {
                    pause = DEFAULT_PAUSE;
                }
            }
        }
        if (pause.isNegative()) {
            return Duration.ZERO;
        }
        return pause.compareTo(MAX_PAUSE) > 0 ? MAX_PAUSE : pause;
    }
}
