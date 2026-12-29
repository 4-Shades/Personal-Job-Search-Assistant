package jobassistant.ui.profile;

import java.util.Objects;
import jobassistant.domain.profile.ProfileSuggestion;

/** A suggested structured field as the list shows it, with the file it came from. */
public record SuggestionRow(ProfileSuggestion suggestion, String text) {

    public SuggestionRow {
        Objects.requireNonNull(suggestion, "suggestion");
        Objects.requireNonNull(text, "text");
    }

    public static SuggestionRow of(ProfileSuggestion suggestion) {
        return new SuggestionRow(suggestion,
                FieldRow.of(suggestion.field()).text() + " (from " + suggestion.source().display() + ")");
    }

    @Override
    public String toString() {
        return text;
    }
}
