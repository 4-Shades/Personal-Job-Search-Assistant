package jobassistant.domain.evidence;

import java.util.Objects;
import jobassistant.domain.UserEdit;

/**
 * A fact about the candidate (SRS-8) with its source and status (SRS-9). Immutable: a change
 * gives a new value with the same {@link #id()}.
 *
 * <p>There are two ways to create one. {@link #enteredByUser} needs a {@link UserEdit} and starts
 * Verified (assumption A12). {@link #derived} needs a document or repository source and starts
 * Inferred (SRS-10). Only the user can make an Inferred item Verified, through {@link #confirm}.
 */
public final class EvidenceItem {

    private final EvidenceId id;
    private final EvidenceType type;
    private final String text;
    private final EvidenceSource source;
    private final EvidenceStatus status;

    private EvidenceItem(EvidenceId id, EvidenceType type, String text, EvidenceSource source,
            EvidenceStatus status) {
        this.id = Objects.requireNonNull(id, "id");
        this.type = Objects.requireNonNull(type, "type");
        this.text = requireText(text);
        this.source = Objects.requireNonNull(source, "source");
        this.status = Objects.requireNonNull(status, "status");
        if (source.isUser() && status != EvidenceStatus.VERIFIED) {
            throw new IllegalArgumentException("Evidence entered by the user is always Verified");
        }
    }

    /** An item the user typed in: Verified, source "Entered by user" (SRS-8, A12). */
    public static EvidenceItem enteredByUser(EvidenceType type, String text, UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        return new EvidenceItem(EvidenceId.random(), type, text, EvidenceSource.enteredByUser(),
                EvidenceStatus.VERIFIED);
    }

    /** An item derived from a document or repository: Inferred until confirmed (SRS-10). */
    public static EvidenceItem derived(EvidenceType type, String text, EvidenceSource source) {
        Objects.requireNonNull(source, "source");
        if (source.isUser()) {
            throw new IllegalArgumentException("Derived evidence needs a document or repository as its source");
        }
        return new EvidenceItem(EvidenceId.random(), type, text, source, EvidenceStatus.INFERRED);
    }

    /**
     * Rebuilds a stored item exactly as it was saved. For the repositories only:
     * {@code ArchitectureTest} allows calls from {@code jobassistant.infra.persistence} alone,
     * because anything else could use it to create Verified evidence without the user.
     */
    public static EvidenceItem restore(EvidenceId id, EvidenceType type, String text, EvidenceSource source,
            EvidenceStatus status) {
        return new EvidenceItem(id, type, text, source, status);
    }

    /** The user confirms the item: Verified, same source and identity (SRS-10). */
    public EvidenceItem confirm(UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        return isVerified() ? this : new EvidenceItem(id, type, text, source, EvidenceStatus.VERIFIED);
    }

    /** The user edits the text. The status is kept: editing an Inferred item does not confirm it. */
    public EvidenceItem withText(String newText, UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        return new EvidenceItem(id, type, newText, source, status);
    }

    public EvidenceId id() {
        return id;
    }

    public EvidenceType type() {
        return type;
    }

    public String text() {
        return text;
    }

    public EvidenceSource source() {
        return source;
    }

    public EvidenceStatus status() {
        return status;
    }

    public boolean isVerified() {
        return status == EvidenceStatus.VERIFIED;
    }

    private static String requireText(String text) {
        Objects.requireNonNull(text, "text");
        String stripped = text.strip();
        if (stripped.isEmpty()) {
            throw new IllegalArgumentException("Evidence text must not be blank");
        }
        return stripped;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof EvidenceItem that
                && id.equals(that.id) && type == that.type && text.equals(that.text)
                && source.equals(that.source) && status == that.status;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, type, text, source, status);
    }

    @Override
    public String toString() {
        return "EvidenceItem[" + id.value() + ", " + type + ", " + status + ", " + source.display() + ", " + text + "]";
    }
}
