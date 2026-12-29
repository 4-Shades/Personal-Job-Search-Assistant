package jobassistant.app.importing;

import java.util.List;
import java.util.Objects;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.ProfileSuggestion;

/** What an import did. */
public sealed interface ImportResult {

    /**
     * @param added          the new Inferred items, in document order
     * @param alreadyPresent items skipped because the knowledge base already had them
     * @param suggestions    structured fields to offer the user, none already in the profile
     */
    record Imported(String fileName, List<EvidenceItem> added, int alreadyPresent,
            List<ProfileSuggestion> suggestions) implements ImportResult {

        public Imported {
            Objects.requireNonNull(fileName, "fileName");
            added = List.copyOf(added);
            suggestions = List.copyOf(suggestions);
        }
    }

    /** Nothing was imported; the reason is in words for the user. */
    record Rejected(String reason) implements ImportResult {

        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
