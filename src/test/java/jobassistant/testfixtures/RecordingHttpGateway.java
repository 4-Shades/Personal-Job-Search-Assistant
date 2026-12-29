package jobassistant.testfixtures;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jobassistant.app.port.HttpCall;
import jobassistant.app.port.HttpFailureException;
import jobassistant.app.port.HttpGateway;
import jobassistant.app.port.HttpReply;

/**
 * Answers scripted URLs and records every request (TDD.md section 3). An unscripted URL gets
 * HTTP 404. {@link #offline()} fails every request as if there were no network.
 */
public final class RecordingHttpGateway implements HttpGateway {

    private final Map<String, HttpReply> replies = new HashMap<>();
    private final List<HttpCall> calls = new ArrayList<>();
    private final List<Instant> callTimes = new ArrayList<>();
    private boolean offline;
    private Clock clock;

    public synchronized RecordingHttpGateway reply(String uri, HttpReply reply) {
        replies.put(uri, reply);
        return this;
    }

    public synchronized RecordingHttpGateway json(String uri, String body) {
        return reply(uri, new HttpReply(200, Map.of("content-type", List.of("application/json")), body));
    }

    /** Records the clock's time of each request, for {@link #callTimes()}. */
    public synchronized RecordingHttpGateway timedBy(Clock requestClock) {
        clock = requestClock;
        return this;
    }

    /** A reply with this status and these headers, and an empty body unless given. */
    public synchronized RecordingHttpGateway status(String uri, int status, Map<String, String> headers, String body) {
        Map<String, List<String>> multi = new HashMap<>();
        headers.forEach((name, value) -> multi.put(name.toLowerCase(java.util.Locale.ROOT), List.of(value)));
        return reply(uri, new HttpReply(status, multi, body));
    }

    /** A 200 reply with this content type and body. */
    public synchronized RecordingHttpGateway page(String uri, String contentType, String body) {
        return status(uri, 200, Map.of("content-type", contentType), body);
    }

    public synchronized RecordingHttpGateway offline() {
        offline = true;
        return this;
    }

    @Override
    public synchronized HttpReply send(HttpCall call) {
        calls.add(call);
        if (clock != null) {
            callTimes.add(clock.instant());
        }
        if (offline) {
            throw new HttpFailureException("No network", null);
        }
        return replies.getOrDefault(call.uri().toString(), new HttpReply(404, Map.of(), "{\"message\":\"Not Found\"}"));
    }

    public synchronized List<HttpCall> calls() {
        return List.copyOf(calls);
    }

    public synchronized List<Instant> callTimes() {
        return List.copyOf(callTimes);
    }

    /** The URLs requested, in order. */
    public synchronized List<String> requestedUris() {
        return calls.stream().map(call -> call.uri().toString()).toList();
    }
}
