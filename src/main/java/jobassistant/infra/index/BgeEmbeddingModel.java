package jobassistant.infra.index;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.onnx.bgesmallenv15q.BgeSmallEnV15QuantizedEmbeddingModel;
import java.util.List;
import jobassistant.app.port.EmbeddingModel;

/**
 * bge-small-en-v1.5 inside this process (decision 0002): no server, and no text leaves the
 * computer. It is loaded on first use, which takes about a second.
 */
public final class BgeEmbeddingModel implements EmbeddingModel {

    @Override
    public List<float[]> embedAll(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }
        BgeSmallEnV15QuantizedEmbeddingModel model;
        try {
            model = Loaded.MODEL;
        } catch (LinkageError e) {
            // A missing native library is an Error, which background work would not report.
            throw new IllegalStateException("The embedding model could not be loaded", e);
        }
        return model.embedAll(texts.stream().map(TextSegment::from).toList()).content().stream()
                .map(Embedding::vector).toList();
    }

    private static final class Loaded {

        static final BgeSmallEnV15QuantizedEmbeddingModel MODEL;

        static {
            // DJL, the tokenizer library, sends usage telemetry and may download native files
            // unless told not to. This application contacts nothing on its own (SRS-86).
            System.setProperty("ai.djl.offline", "true");
            System.setProperty("OPT_OUT_TRACKING", "true");
            MODEL = new BgeSmallEnV15QuantizedEmbeddingModel();
        }
    }
}
