package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.List;
import jobassistant.app.port.SubmissionLog;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.SubmissionAttempt;

public final class InMemorySubmissionLog implements SubmissionLog {

    private final List<SubmissionAttempt> attempts = new ArrayList<>();

    @Override
    public void record(SubmissionAttempt attempt) {
        attempts.add(attempt);
    }

    @Override
    public List<SubmissionAttempt> of(PackageId application) {
        return attempts.stream().filter(attempt -> attempt.application().equals(application)).toList();
    }
}
