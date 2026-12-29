package jobassistant.testfixtures;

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
    private boolean offline;

    public synchronized RecordingHttpGateway reply(String uri, HttpReply reply) {
        replies.put(uri, reply);
        return this;
    }

    public synchronized RecordingHttpGateway json(String uri, String body) {
        return reply(uri, new HttpReply(200, Map.of("content-type", List.of("application/json")), body));
    }

    public synchronized RecordingHttpGateway offline() {
        offline = true;
        return this;
    }

    @Override
    public synchronized HttpReply send(HttpCall call) {
        calls.add(call);
        if (offline) {
            throw new HttpFailureException("No network", null);
        }
        return replies.getOrDefault(call.uri().toString(), new HttpReply(404, Map.of(), "{\"message\":\"Not Found\"}"));
    }

    public synchronized List<HttpCall> calls() {
        return List.copyOf(calls);
    }

    /** The URLs requested, in order. */
    public synchronized List<String> requestedUris() {
        return calls.stream().map(call -> call.uri().toString()).toList();
    }
}
