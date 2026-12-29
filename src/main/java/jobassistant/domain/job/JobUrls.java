package jobassistant.domain.job;

import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.StringJoiner;

/**
 * URL equality for deduplication (SRS-18), as confirmed in assumption A4: the scheme and host are
 * compared in lower case, and the fragment, trailing slashes and {@code utm_*} parameters are
 * ignored. The path and every other query parameter count, in their order.
 */
public final class JobUrls {

    private JobUrls() {
    }

    /** The form two URLs are compared in. */
    public static String normalize(URI url) {
        Objects.requireNonNull(url, "url");
        if (url.isOpaque() || url.getRawAuthority() == null) {
            return url.toString();
        }
        StringBuilder normalized = new StringBuilder();
        if (url.getScheme() != null) {
            normalized.append(url.getScheme().toLowerCase(Locale.ROOT)).append("://");
        }
        String host = url.getHost();
        normalized.append(host == null ? url.getRawAuthority() : host.toLowerCase(Locale.ROOT));
        if (host != null && url.getPort() != -1) {
            normalized.append(':').append(url.getPort());
        }
        String path = url.getRawPath() == null ? "" : url.getRawPath();
        int end = path.length();
        while (end > 0 && path.charAt(end - 1) == '/') {
            end--;
        }
        normalized.append(path, 0, end);
        String query = query(url.getRawQuery());
        if (!query.isEmpty()) {
            normalized.append('?').append(query);
        }
        return normalized.toString();
    }

    private static String query(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return "";
        }
        StringJoiner kept = new StringJoiner("&");
        for (String parameter : rawQuery.split("&")) {
            if (!parameter.isEmpty() && !parameter.toLowerCase(Locale.ROOT).startsWith("utm_")) {
                kept.add(parameter);
            }
        }
        return kept.toString();
    }
}
