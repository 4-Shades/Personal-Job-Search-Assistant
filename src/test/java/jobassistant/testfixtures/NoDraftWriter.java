package jobassistant.testfixtures;

import java.util.List;
import jobassistant.app.port.DraftWriter;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.domain.evidence.EvidenceItem;

/** For tests without a language model. */
public final class NoDraftWriter implements DraftWriter {

    @Override
    public Reply bullets(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
        throw new LlmUnavailableException("No model in this test", null);
    }

    @Override
    public Reply letter(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
        throw new LlmUnavailableException("No model in this test", null);
    }
}
