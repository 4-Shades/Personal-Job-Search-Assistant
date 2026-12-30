package jobassistant.domain.document;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import jobassistant.domain.profile.StructuredField;

/**
 * What a resume or cover letter says: fields copied from the profile (SRS-37), claims with their
 * evidence (SRS-36), and for a letter a fixed opening and closing that state nothing about the
 * candidate's background. Immutable.
 *
 * @param opening empty for a resume
 * @param closing empty for a resume
 */
public record DocumentBody(DocumentKind kind, String opening, List<StructuredField> fields,
        List<SectionClaim> claims, String closing) {

    public DocumentBody {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(opening, "opening");
        Objects.requireNonNull(closing, "closing");
        fields = List.copyOf(fields);
        claims = List.copyOf(claims);
        for (SectionClaim claim : claims) {
            if ((claim.section() == Section.LETTER) != (kind == DocumentKind.COVER_LETTER)) {
                throw new IllegalArgumentException("A " + kind.label().toLowerCase(Locale.ROOT)
                        + " has no section " + claim.section());
            }
        }
    }

    DocumentBody withClaim(Claim changed) {
        return with(fields, claims.stream().map(placed -> placed.claim().id().equals(changed.id())
                ? new SectionClaim(placed.section(), changed) : placed).toList());
    }

    DocumentBody without(ClaimId claim) {
        return with(fields, claims.stream().filter(placed -> !placed.claim().id().equals(claim)).toList());
    }

    DocumentBody withFields(List<StructuredField> newFields) {
        return with(newFields, claims);
    }

    private DocumentBody with(List<StructuredField> newFields, List<SectionClaim> newClaims) {
        return new DocumentBody(kind, opening, newFields, newClaims, closing);
    }

    List<Claim> claimsIn(Section section) {
        return claims.stream().filter(placed -> placed.section() == section).map(SectionClaim::claim).toList();
    }

    /** Checks every claim (SRS-39). A field that is not in the profile as written blocks export. */
    public DocumentReview review(ClaimFacts facts) {
        return DocumentReview.reopen(fields, claims.stream().map(SectionClaim::claim).toList(), facts);
    }
}
