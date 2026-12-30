package jobassistant.infra.llm;

import dev.langchain4j.exception.LangChain4jException;
import dev.langchain4j.exception.ModelNotFoundException;
import dev.langchain4j.exception.TimeoutException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.util.function.Supplier;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.app.port.OllamaEndpoint;

/** Tells failures that mean Ollama is unavailable from errors in the program (SRS-3). */
final class OllamaFailures {

    private OllamaFailures() {
    }

    /**
     * Runs the call.
     *
     * @param retry what the user should do once Ollama works again, such as "analyze the job again"
     * @throws LlmUnavailableException if the model could not be asked, with a message for the user
     */
    static <T> T translate(OllamaEndpoint endpoint, String retry, Supplier<T> call) {
        try {
            return call.get();
        } catch (RuntimeException e) {
            // LangChain4j wraps a refused connection in a plain RuntimeException, not its own type.
            if (e instanceof LangChain4jException || hasCause(e, IOException.class)) {
                throw new LlmUnavailableException(message(endpoint, retry, e), e);
            }
            throw e;
        }
    }

    private static String message(OllamaEndpoint endpoint, String retry, RuntimeException failure) {
        if (failure instanceof ModelNotFoundException) {
            return "The model " + endpoint.model() + " is not installed. Run this command: ollama pull "
                    + endpoint.model();
        }
        if (hasCause(failure, ConnectException.class)) {
            return "Ollama did not answer at " + endpoint.address() + ". Start Ollama, then " + retry + ".";
        }
        if (failure instanceof TimeoutException || hasCause(failure, HttpTimeoutException.class)) {
            return "The model " + endpoint.model()
                    + " did not finish in time. Try again, or choose a smaller model in Settings.";
        }
        return "Ollama reported an error for the model " + endpoint.model() + ". Check Ollama, then " + retry + ".";
    }

    private static boolean hasCause(Throwable failure, Class<? extends Throwable> type) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
