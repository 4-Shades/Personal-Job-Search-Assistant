package jobassistant.app.port;

import java.util.List;
import java.util.Objects;
import jobassistant.domain.job.JobAnalysis;

/**
 * Reads requirements from a job description with the language model, one call at a time (SRS-21).
 * The description is untrusted: implementations pass it to the model as data only and offer the
 * model no tools, so a call can do nothing but return a {@link Reply} (SRS-25).
 */
@FunctionalInterface
public interface RequirementReader {

    /**
     * Makes one call to the model.
     *
     * @param attempt 1 for the first try; a later attempt must be able to give a different answer
     * @throws LlmUnavailableException if the model could not be asked
     */
    Reply read(OllamaEndpoint endpoint, String description, int attempt);

    /** The model's answer. */
    sealed interface Reply {

        /**
         * @param wholeDescription    false when the description was too long and only its beginning was read
         * @param instructionsLeftOut true when text addressed to an AI was left out (SRS-25)
         */
        record Valid(JobAnalysis analysis, boolean wholeDescription, boolean instructionsLeftOut)
                implements Reply {

            public Valid {
                Objects.requireNonNull(analysis, "analysis");
            }
        }

        /** The output did not parse or failed validation (SRS-23). */
        record Invalid(List<String> problems) implements Reply {

            public Invalid {
                problems = List.copyOf(problems);
            }
        }
    }
}
