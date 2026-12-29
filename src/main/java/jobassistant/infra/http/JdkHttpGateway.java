package jobassistant.infra.http;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import jobassistant.app.port.HttpCall;
import jobassistant.app.port.HttpFailureException;
import jobassistant.app.port.HttpGateway;
import jobassistant.app.port.HttpReply;

/**
 * {@link HttpGateway} with java.net.http: system proxy settings, timeouts, no cookies. Normal
 * redirects are followed, except by {@link #withoutRedirects}, which job discovery uses so that
 * it can see and stop at a redirect to a login page (SRS-16).
 */
public final class JdkHttpGateway implements HttpGateway {

    private final HttpClient client;
    private final Duration requestTimeout;

    public JdkHttpGateway() {
        this(Duration.ofSeconds(10), Duration.ofSeconds(30));
    }

    public JdkHttpGateway(Duration connectTimeout, Duration requestTimeout) {
        this(connectTimeout, requestTimeout, HttpClient.Redirect.NORMAL);
    }

    private JdkHttpGateway(Duration connectTimeout, Duration requestTimeout, HttpClient.Redirect redirects) {
        this.requestTimeout = Objects.requireNonNull(requestTimeout, "requestTimeout");
        this.client = HttpClient.newBuilder()
                .connectTimeout(Objects.requireNonNull(connectTimeout, "connectTimeout"))
                .followRedirects(redirects)
                .build();
    }

    /** A gateway that returns redirects as replies instead of following them. */
    public static JdkHttpGateway withoutRedirects(Duration connectTimeout, Duration requestTimeout) {
        return new JdkHttpGateway(connectTimeout, requestTimeout, HttpClient.Redirect.NEVER);
    }

    /** {@link #withoutRedirects} with a 10 s connect and 30 s request timeout. */
    public static JdkHttpGateway withoutRedirects() {
        return withoutRedirects(Duration.ofSeconds(10), Duration.ofSeconds(30));
    }

    @Override
    public HttpReply send(HttpCall call) {
        Objects.requireNonNull(call, "call");
        HttpRequest.Builder request = HttpRequest.newBuilder(call.uri())
                .timeout(requestTimeout)
                .method(call.method(), HttpRequest.BodyPublishers.noBody());
        call.headers().forEach(request::header);
        try {
            HttpResponse<String> response = client.send(request.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, List<String>> headers = new HashMap<>();
            response.headers().map().forEach((name, values) -> headers.put(name.toLowerCase(Locale.ROOT), values));
            return new HttpReply(response.statusCode(), headers, response.body());
        } catch (IOException e) {
            throw new HttpFailureException("No reply from " + call.uri().getHost(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new HttpFailureException("Interrupted while waiting for " + call.uri().getHost(), e);
        }
    }
}
