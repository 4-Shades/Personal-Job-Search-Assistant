package jobassistant.app.port;

import java.util.List;

/** Imported files, kept inside the vault (SRS-79). Use inside {@link Transactions}. */
public interface DocumentStore {

    /** Stores the file unless one with the same bytes is already stored; true if it was stored. */
    boolean storeIfNew(DocumentContent document);

    /** The names of the stored files, oldest first. */
    List<String> fileNames();
}
