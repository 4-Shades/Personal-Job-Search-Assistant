package jobassistant.domain.document;

import java.util.Objects;

/** A claim and its place in the document. */
public record SectionClaim(Section section, Claim claim) {

    public SectionClaim {
        Objects.requireNonNull(section, "section");
        Objects.requireNonNull(claim, "claim");
    }
}
