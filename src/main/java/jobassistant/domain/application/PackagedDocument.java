package jobassistant.domain.application;

import java.util.Arrays;
import java.util.Objects;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersionId;

/** One document version in a package, with the exact bytes that would be sent. Immutable. */
public final class PackagedDocument {

    private final DocumentKind kind;
    private final DocumentVersionId version;
    private final byte[] content;

    public PackagedDocument(DocumentKind kind, DocumentVersionId version, byte[] content) {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.version = Objects.requireNonNull(version, "version");
        this.content = content.clone();
    }

    public DocumentKind kind() {
        return kind;
    }

    public DocumentVersionId version() {
        return version;
    }

    /** A copy, so the approved bytes cannot be changed. */
    public byte[] content() {
        return content.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PackagedDocument that && kind == that.kind && version.equals(that.version)
                && Arrays.equals(content, that.content);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, version, Arrays.hashCode(content));
    }

    /** Without the content, which is personal. */
    @Override
    public String toString() {
        return "PackagedDocument[" + kind + ", " + version.value() + ", " + content.length + " bytes]";
    }
}
