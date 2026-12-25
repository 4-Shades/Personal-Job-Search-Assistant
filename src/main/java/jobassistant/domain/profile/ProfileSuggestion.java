package jobassistant.domain.profile;

import java.util.Objects;
import jobassistant.domain.evidence.EvidenceSource;

/**
 * A structured field found by an import. It is offered to the user and joins the profile only
 * when the user accepts it (SRS-10, SRS-12).
 */
public record ProfileSuggestion(StructuredField field, EvidenceSource source) {

    public ProfileSuggestion {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(source, "source");
        if (source.isUser()) {
            throw new IllegalArgumentException("A suggestion comes from a document or repository, not the user");
        }
    }
}
