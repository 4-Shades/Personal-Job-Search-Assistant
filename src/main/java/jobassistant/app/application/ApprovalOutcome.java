package jobassistant.app.application;

import java.util.List;
import java.util.Objects;
import jobassistant.domain.application.EarlierApplication;

/** What became of the user's approval. */
public sealed interface ApprovalOutcome {

    record Approved(ApplicationEntry entry) implements ApprovalOutcome {

        public Approved {
            Objects.requireNonNull(entry, "entry");
        }
    }

    /**
     * Nothing was approved: the user applied for this position before and has not been told (SRS-51).
     * Approving again with this list says that they have.
     */
    record AppliedBefore(List<EarlierApplication> earlier) implements ApprovalOutcome {

        public AppliedBefore {
            earlier = List.copyOf(earlier);
        }
    }
}
