package jobassistant.app.document;

import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.document.DocumentVersion;

/** How generating a job's documents ended. */
public sealed interface GenerationOutcome {

    /**
     * Saved as new versions.
     *
     * @param letter          empty if the model gave no sentence the evidence supports
     * @param rejectedBullets proposals the evidence does not support; those bullets keep the evidence's words
     * @param rejectedLetter  proposals the evidence does not support; those sentences are left out
     */
    record Generated(DocumentVersion resume, Optional<DocumentVersion> letter, int rejectedBullets, int rejectedLetter)
            implements GenerationOutcome {

        public Generated {
            Objects.requireNonNull(resume, "resume");
            Objects.requireNonNull(letter, "letter");
        }
    }

    /** There is no Verified experience, project or skill to write about. */
    record NoEvidence() implements GenerationOutcome {
    }

    /** The job has no requirements to choose the evidence by. */
    record NotAnalyzed() implements GenerationOutcome {
    }

    /** Nothing was saved. The reason is written for the user. */
    record LlmUnavailable(String reason) implements GenerationOutcome {
    }

    /** The job was deleted or merged meanwhile. */
    record JobGone() implements GenerationOutcome {
    }
}
