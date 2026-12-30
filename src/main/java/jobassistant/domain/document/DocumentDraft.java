package jobassistant.domain.document;

import java.util.List;
import java.util.Objects;
import jobassistant.domain.profile.StructuredField;

/**
 * A document being edited, with the check of its claims. Immutable: a change gives a new draft, in
 * which only the claims the change affects were checked again (SRS-41).
 */
public final class DocumentDraft {

    private final DocumentBody body;
    private final DocumentReview review;

    private DocumentDraft(DocumentBody body, DocumentReview review) {
        this.body = body;
        this.review = review;
    }

    public static DocumentDraft open(DocumentBody body, ClaimFacts facts) {
        Objects.requireNonNull(body, "body");
        return new DocumentDraft(body, body.review(facts));
    }

    public DocumentBody body() {
        return body;
    }

    public DocumentReview review() {
        return review;
    }

    /** Replaces the claim with the same id. */
    public DocumentDraft change(Claim changed, ClaimFacts facts) {
        return new DocumentDraft(body.withClaim(changed), review.edit(changed, facts));
    }

    public DocumentDraft remove(ClaimId claim) {
        return new DocumentDraft(body.without(claim), review.remove(claim));
    }

    /** After evidence or the profile changed. */
    public DocumentDraft recheck(ClaimFacts facts) {
        return new DocumentDraft(body, review.recheck(facts));
    }

    /** Copies the fields from the profile again (SRS-37). */
    public DocumentDraft withFields(List<StructuredField> fields, ClaimFacts facts) {
        return open(body.withFields(fields), facts);
    }
}
