package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import jobassistant.app.port.EmbeddingModel;

/**
 * Deterministic vectors without a model: each word adds to one of 1,024 places, so texts that share
 * words are similar and texts that share none are not. Records what it was asked to embed.
 */
public final class HashEmbeddingModel implements EmbeddingModel {

    private static final int SIZE = 1024;

    private final List<String> embedded = new ArrayList<>();

    @Override
    public synchronized List<float[]> embedAll(List<String> texts) {
        embedded.addAll(texts);
        return texts.stream().map(HashEmbeddingModel::vector).toList();
    }

    /** Every text embedded so far, in order. */
    public synchronized List<String> embedded() {
        return List.copyOf(embedded);
    }

    private static float[] vector(String text) {
        float[] vector = new float[SIZE];
        for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}+#.]+")) {
            if (!word.isEmpty()) {
                vector[Math.floorMod(word.hashCode(), SIZE)] += 1;
            }
        }
        return vector;
    }
}
