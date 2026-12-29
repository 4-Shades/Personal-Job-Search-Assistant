package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import jobassistant.app.port.DocumentContent;
import jobassistant.app.port.DocumentStore;

/** Imported files kept in memory; a file with the same bytes is stored once. */
public final class InMemoryDocumentStore implements DocumentStore {

    private final List<DocumentContent> documents = new ArrayList<>();

    @Override
    public synchronized boolean storeIfNew(DocumentContent document) {
        if (documents.stream().anyMatch(stored -> Arrays.equals(stored.bytes(), document.bytes()))) {
            return false;
        }
        documents.add(document);
        return true;
    }

    @Override
    public synchronized List<String> fileNames() {
        return documents.stream().map(DocumentContent::fileName).toList();
    }
}
