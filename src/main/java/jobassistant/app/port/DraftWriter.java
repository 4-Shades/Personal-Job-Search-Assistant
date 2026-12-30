package jobassistant.app.port;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;

/**
 * Words resume bullets and cover letter sentences with the language model, one call at a time
 * (SRS-34, SRS-35). What it returns is only a proposal: the caller checks every sentence against
 * the evidence.
 *
 * <p>There is no way to pass the job's text. A model that sees what a job asks for tends to claim it
 * (decision 0014), and text planted in a listing cannot reach these calls (SRS-25).
 */
public interface DraftWriter {

    /**
     * Rewords each item as a resume bullet.
     *
     * @param attempt 1 for the first try; a later attempt must be able to give a different answer
     * @throws LlmUnavailableException if the model could not be asked
     */
    Reply bullets(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt);

    /**
     * Words each item as a first person sentence for a cover letter.
     *
     * @param attempt as for {@link #bullets}
     * @throws LlmUnavailableException if the model could not be asked
     */
    Reply letter(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt);

    /** A sentence and the items the model says it is based on. */
    record Sentence(String text, Set<EvidenceId> evidence) {

        public Sentence {
            Objects.requireNonNull(text, "text");
            evidence = Set.copyOf(evidence);
        }
    }

    /** The model's answer. */
    sealed interface Reply {

        record Written(List<Sentence> sentences) implements Reply {

            public Written {
                sentences = List.copyOf(sentences);
            }
        }

        /** The output did not parse or held no sentence. */
        record Invalid(List<String> problems) implements Reply {

            public Invalid {
                problems = List.copyOf(problems);
            }
        }
    }
}
