package jobassistant.app.github;

import java.util.List;
import java.util.Objects;
import jobassistant.domain.evidence.EvidenceItem;

/** What a GitHub import did. */
public sealed interface GitHubImportResult {

    /**
     * @param repositoriesRead how many of the selected repositories were read
     * @param failures         one line per repository that could not be read
     */
    record Imported(List<EvidenceItem> added, int alreadyPresent, int repositoriesRead, List<String> failures)
            implements GitHubImportResult {

        public Imported {
            added = List.copyOf(added);
            failures = List.copyOf(failures);
        }
    }

    record Failed(String reason) implements GitHubImportResult {

        public Failed {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
