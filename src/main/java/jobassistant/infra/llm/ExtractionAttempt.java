package jobassistant.infra.llm;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The outcome of one extraction call: the raw model output, the parsed
 * requirements if the output was valid, and the problems if it was not (SRS-23).
 */
public record ExtractionAttempt(
        String rawOutput,
        ExtractedJobRequirements parsed,
        List<String> problems,
        Duration elapsed) {

    public ExtractionAttempt {
        problems = List.copyOf(problems);
    }

    static ExtractionAttempt valid(String rawOutput, ExtractedJobRequirements parsed, Duration elapsed) {
        return new ExtractionAttempt(rawOutput, parsed, List.of(), elapsed);
    }

    static ExtractionAttempt invalid(String rawOutput, List<String> problems, Duration elapsed) {
        return new ExtractionAttempt(rawOutput, null, problems, elapsed);
    }

    public boolean isValid() {
        return parsed != null && problems.isEmpty();
    }

    /** The parsed requirements, present only when the output passed validation. */
    public Optional<ExtractedJobRequirements> requirements() {
        return isValid() ? Optional.of(parsed) : Optional.empty();
    }
}
