package jobassistant.app.port;

import java.util.List;

/** Turns texts into vectors whose angle shows how alike the texts are. Runs on this computer only. */
@FunctionalInterface
public interface EmbeddingModel {

    /** One vector per text, in order. */
    List<float[]> embedAll(List<String> texts);
}
