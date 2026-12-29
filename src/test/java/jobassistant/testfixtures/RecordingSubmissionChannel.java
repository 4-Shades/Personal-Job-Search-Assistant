package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.List;
import jobassistant.app.port.SubmissionChannel;
import jobassistant.domain.application.ApplicationPackage;

/** Records what was sent and answers as told. */
public final class RecordingSubmissionChannel implements SubmissionChannel {

    private final List<ApplicationPackage> sent = new ArrayList<>();
    private Result answer = new Result.Sent();
    private RuntimeException failure;

    public void answer(Result next) {
        answer = next;
        failure = null;
    }

    /** The connection breaks after the package left: nobody knows whether it arrived. */
    public void failWith(RuntimeException next) {
        failure = next;
    }

    @Override
    public Result submit(ApplicationPackage application) {
        sent.add(application);
        if (failure != null) {
            throw failure;
        }
        return answer;
    }

    public List<ApplicationPackage> sent() {
        return List.copyOf(sent);
    }
}
