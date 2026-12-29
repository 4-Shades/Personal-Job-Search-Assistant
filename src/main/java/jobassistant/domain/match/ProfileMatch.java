package jobassistant.domain.match;

import java.util.Objects;
import jobassistant.domain.profile.StructuredField;

/** A degree or certification of the profile that supports a qualification, strongly or partly. */
public record ProfileMatch(StructuredField field, MatchStrength strength) {

    public ProfileMatch {
        Objects.requireNonNull(field, "field");
        if (strength != MatchStrength.STRONG && strength != MatchStrength.PARTIAL) {
            throw new IllegalArgumentException("A matching profile field is Strong or Partial");
        }
    }
}
