package jobassistant.app.github;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import jobassistant.app.importing.EvidenceSplitter.Candidate;
import jobassistant.app.importing.KnownEvidence;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.app.port.GitHubAccount;
import jobassistant.app.port.GitHubClient;
import jobassistant.app.port.GitHubException;
import jobassistant.app.port.RepositoryDetails;
import jobassistant.app.port.Transactions;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;

/**
 * Lists the account's repositories, then reads only the ones the user selects (SRS-5) and saves
 * their evidence as Inferred with the repository as its source (SRS-10). The requests carry the
 * token and repository names only, never candidate data (SRS-86).
 */
public final class ImportRepositories {

    static final String NEEDS_ACCOUNT = "Add your GitHub user name in Settings first";

    private final Transactions transactions;
    private final GitHubClient client;
    private final ManageGitHubAccount account;
    private final EvidenceRepository evidence;

    public ImportRepositories(Transactions transactions, GitHubClient client, ManageGitHubAccount account,
            EvidenceRepository evidence) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.client = Objects.requireNonNull(client, "client");
        this.account = Objects.requireNonNull(account, "account");
        this.evidence = Objects.requireNonNull(evidence, "evidence");
    }

    public GitHubListResult list() {
        Optional<GitHubAccount> current = account.account();
        if (current.isEmpty()) {
            return new GitHubListResult.Failed(NEEDS_ACCOUNT);
        }
        try {
            return new GitHubListResult.Listed(client.listRepositories(current.get()));
        } catch (GitHubException e) {
            return new GitHubListResult.Failed(e.getMessage());
        }
    }

    /** Reads each selected repository; one that fails is reported and the others still count. */
    public GitHubImportResult importSelected(Collection<String> fullNames) {
        Objects.requireNonNull(fullNames, "fullNames");
        Optional<GitHubAccount> current = account.account();
        if (current.isEmpty()) {
            return new GitHubImportResult.Failed(NEEDS_ACCOUNT);
        }
        List<RepositoryDetails> read = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        for (String fullName : fullNames) {
            try {
                read.add(client.read(current.get(), fullName));
            } catch (GitHubException e) {
                failures.add(fullName + ": " + e.getMessage());
            }
        }
        return transactions.inTransaction(() -> {
            KnownEvidence known = KnownEvidence.of(evidence.findAll());
            List<EvidenceItem> added = new ArrayList<>();
            int alreadyPresent = 0;
            for (RepositoryDetails repository : read) {
                EvidenceSource source = EvidenceSource.repository(repository.fullName());
                for (Candidate candidate : RepositoryEvidence.candidates(repository)) {
                    if (!known.addIfNew(candidate.type(), candidate.text())) {
                        alreadyPresent++;
                        continue;
                    }
                    EvidenceItem item = EvidenceItem.derived(candidate.type(), candidate.text(), source);
                    evidence.save(item);
                    added.add(item);
                }
            }
            return new GitHubImportResult.Imported(added, alreadyPresent, read.size(), failures);
        });
    }
}
