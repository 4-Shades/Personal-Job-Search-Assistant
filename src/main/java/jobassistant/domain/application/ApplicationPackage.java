package jobassistant.domain.application;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import jobassistant.domain.job.JobId;

/**
 * Exactly what one application would send, and where (SRS-45). Immutable: a change gives a package
 * with the same id, a higher revision and another {@link #hash()}, so an approval of the earlier
 * one no longer matches (SRS-47). Changing a value back is a change too.
 */
public final class ApplicationPackage {

    private final PackageId id;
    private final JobId job;
    private final long revision;
    private final Optional<URI> destination;
    private final List<PackagedDocument> documents;
    private final SortedMap<String, String> fields;
    private final PackageHash hash;

    private ApplicationPackage(PackageId id, JobId job, long revision, Optional<URI> destination,
            List<PackagedDocument> documents, Map<String, String> fields) {
        this.id = Objects.requireNonNull(id, "id");
        this.job = Objects.requireNonNull(job, "job");
        this.revision = revision;
        this.destination = Objects.requireNonNull(destination, "destination");
        this.documents = List.copyOf(documents);
        if (this.documents.stream().map(PackagedDocument::kind).distinct().count() != this.documents.size()) {
            throw new IllegalArgumentException("A package holds at most one document of each kind");
        }
        SortedMap<String, String> copy = new TreeMap<>();
        fields.forEach((name, value) -> copy.put(Objects.requireNonNull(name, "field name"),
                Objects.requireNonNull(value, "field value")));
        this.fields = Collections.unmodifiableSortedMap(copy);
        this.hash = computeHash();
    }

    /**
     * A new package.
     *
     * @param destination where it would be sent, if known
     * @param fields      the application form's values by name
     */
    public static ApplicationPackage prepare(PackageId id, JobId job, Optional<URI> destination,
            List<PackagedDocument> documents, Map<String, String> fields) {
        return new ApplicationPackage(id, job, 0, destination, documents, fields);
    }

    /** Rebuilds a stored package with the revision it had. For persistence only. */
    public static ApplicationPackage restore(PackageId id, JobId job, long revision, Optional<URI> destination,
            List<PackagedDocument> documents, Map<String, String> fields) {
        return new ApplicationPackage(id, job, revision, destination, documents, fields);
    }

    public PackageId id() {
        return id;
    }

    public JobId job() {
        return job;
    }

    /** Counts the changes since the package was prepared. */
    public long revision() {
        return revision;
    }

    public Optional<URI> destination() {
        return destination;
    }

    public List<PackagedDocument> documents() {
        return documents;
    }

    /** In name order. */
    public SortedMap<String, String> fields() {
        return fields;
    }

    public PackageHash hash() {
        return hash;
    }

    public ApplicationPackage withField(String name, String value) {
        SortedMap<String, String> changed = new TreeMap<>(fields);
        changed.put(name, value);
        return changedTo(destination, documents, changed);
    }

    public ApplicationPackage withoutField(String name) {
        SortedMap<String, String> changed = new TreeMap<>(fields);
        changed.remove(name);
        return changedTo(destination, documents, changed);
    }

    /** Adds the document, replacing the one of the same kind. */
    public ApplicationPackage withDocument(PackagedDocument document) {
        List<PackagedDocument> changed = new ArrayList<>(documents);
        int place = 0;
        while (place < changed.size() && changed.get(place).kind() != document.kind()) {
            place++;
        }
        if (place < changed.size()) {
            changed.set(place, document);
        } else {
            changed.add(document);
        }
        return changedTo(destination, changed, fields);
    }

    public ApplicationPackage withDestination(URI address) {
        return changedTo(Optional.of(address), documents, fields);
    }

    private ApplicationPackage changedTo(Optional<URI> newDestination, List<PackagedDocument> newDocuments,
            SortedMap<String, String> newFields) {
        if (newDestination.equals(destination) && newDocuments.equals(documents) && newFields.equals(fields)) {
            return this;
        }
        return new ApplicationPackage(id, job, Math.incrementExact(revision), newDestination, newDocuments, newFields);
    }

    /** Every part is written with its length, so that no two different packages give the same bytes. */
    private PackageHash computeHash() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            write(out, id.value().toString());
            write(out, job.value().toString());
            out.writeLong(revision);
            write(out, destination.map(URI::toString).orElse(""));
            out.writeInt(documents.size());
            for (PackagedDocument document : documents) {
                write(out, document.kind().name());
                write(out, document.version().value().toString());
                write(out, document.content());
            }
            out.writeInt(fields.size());
            for (Map.Entry<String, String> field : fields.entrySet()) {
                write(out, field.getKey());
                write(out, field.getValue());
            }
            return new PackageHash(HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java platform has SHA-256", e);
        }
    }

    private static void write(DataOutputStream out, String text) throws IOException {
        write(out, text.getBytes(StandardCharsets.UTF_8));
    }

    private static void write(DataOutputStream out, byte[] part) throws IOException {
        out.writeInt(part.length);
        out.write(part);
    }

    /** Without field values, which are personal. */
    @Override
    public String toString() {
        return "ApplicationPackage[" + id.value() + ", revision " + revision + "]";
    }
}
