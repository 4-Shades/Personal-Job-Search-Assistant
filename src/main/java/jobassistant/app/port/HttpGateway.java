package jobassistant.app.port;

/**
 * Every request to an outside service goes through here, so tests can record and script them
 * (TDD.md section 3): GitHub (SRS-5) now, job sources from phase 13 (V6, V8).
 */
public interface HttpGateway {

    /**
     * @return the reply, whatever its status
     * @throws HttpFailureException if no reply came
     */
    HttpReply send(HttpCall call);
}
