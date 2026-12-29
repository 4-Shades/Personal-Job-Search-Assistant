package jobassistant.infra.index;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import jobassistant.app.port.EmbeddingModel;
import jobassistant.app.port.EvidenceIndex;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;

/** Vectors of the evidence texts in memory only; a search compares with every item, which is quick for thousands. */
public final class InMemoryEvidenceIndex implements EvidenceIndex {

    private record Entry(EvidenceItem item, float[] vector) {
    }

    private final EmbeddingModel model;
    private Map<EvidenceId, Entry> entries = Map.of();

    public InMemoryEvidenceIndex(EmbeddingModel model) {
        this.model = Objects.requireNonNull(model, "model");
    }

    @Override
    public synchronized void update(Collection<EvidenceItem> items) {
        List<EvidenceItem> changed = items.stream().filter(item -> !hasTextOf(item)).toList();
        List<float[]> vectors = changed.isEmpty() ? List.of()
                : model.embedAll(changed.stream().map(EvidenceItem::text).toList());
        Map<EvidenceId, float[]> embedded = new LinkedHashMap<>();
        for (int i = 0; i < changed.size(); i++) {
            embedded.put(changed.get(i).id(), unit(vectors.get(i)));
        }
        // Built anew and swapped in at the end: if embedding fails, nothing is half updated.
        Map<EvidenceId, Entry> updated = new LinkedHashMap<>();
        for (EvidenceItem item : items) {
            float[] vector = embedded.get(item.id());
            updated.put(item.id(), new Entry(item, vector != null ? vector : entries.get(item.id()).vector()));
        }
        entries = updated;
    }

    @Override
    public synchronized List<Hit> search(String text, EvidenceStatus status) {
        List<Entry> searched = entries.values().stream().filter(entry -> entry.item().status() == status).toList();
        if (searched.isEmpty()) {
            return List.of();
        }
        float[] query = unit(model.embedAll(List.of(text)).getFirst());
        return searched.stream()
                .map(entry -> new Hit(entry.item(), dot(query, entry.vector())))
                .sorted(Comparator.comparingDouble(Hit::similarity).reversed())
                .toList();
    }

    @Override
    public synchronized int size() {
        return entries.size();
    }

    private boolean hasTextOf(EvidenceItem item) {
        Entry entry = entries.get(item.id());
        return entry != null && entry.item().text().equals(item.text());
    }

    private static float[] unit(float[] vector) {
        double length = Math.sqrt(dot(vector, vector));
        float[] unit = new float[vector.length];
        for (int i = 0; i < vector.length && length > 0; i++) {
            unit[i] = (float) (vector[i] / length);
        }
        return unit;
    }

    private static double dot(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += (double) a[i] * b[i];
        }
        return sum;
    }
}
