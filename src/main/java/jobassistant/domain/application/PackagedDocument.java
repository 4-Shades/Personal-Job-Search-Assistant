package jobassistant.domain.application;

import java.util.Arrays;
import java.util.Objects;

/** One document version in a package, with the exact bytes that would be sent. Immutable. */
public final class PackagedDocument {

    /** What the document is. */
    public enum Kind {
        RESUME,
        COVER_LETTER
    }

    private final Kind kind;
    private final DocumentVersionId version;
    private final byte[] content;

    public PackagedDocument(Kind kind, DocumentVersionId version, byte[] content) {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.version = Objects.requireNonNull(version, "version");
        this.content = content.clone();
    }

    public Kind kind() {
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
