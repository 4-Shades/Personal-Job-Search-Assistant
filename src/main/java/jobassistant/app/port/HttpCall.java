package jobassistant.app.port;

import java.net.URI;
import java.util.Map;
import java.util.Objects;

/** An HTTP request. Its text form never shows header values, which may hold a token (SRS-85). */
public record HttpCall(String method, URI uri, Map<String, String> headers) {

    public HttpCall {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(uri, "uri");
        headers = Map.copyOf(headers);
    }

    public static HttpCall get(URI uri, Map<String, String> headers) {
        return new HttpCall("GET", uri, headers);
    }

    @Override
    public String toString() {
        return "HttpCall[" + method + " " + uri + ", headers " + headers.keySet() + "]";
    }
}
