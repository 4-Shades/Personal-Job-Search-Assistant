package jobassistant.app.github;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.List;
import jobassistant.app.port.RepositorySummary;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.testfixtures.GitHubFixtures;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryCredentialStore;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import jobassistant.testfixtures.RecordingHttpGateway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 4: only the selected GitHub repositories are read (SRS-5). */
@Tag("usecase")
@Tag("SRS-5")
@DisplayName("Import GitHub repositories")
class ImportRepositoriesTest {

    private final RecordingHttpGateway gateway = GitHubFixtures.account();
    private final InMemoryCredentialStore credentials = new InMemoryCredentialStore();
    private final InMemoryEvidenceRepository evidence = new InMemoryEvidenceRepository();
    private final ManageGitHubAccount account = new ManageGitHubAccount(new ImmediateTransactions(), credentials);
    private final ImportRepositories importer = new ImportRepositories(new ImmediateTransactions(),
            new GitHubApiClient(gateway, Clock.systemUTC()), account, evidence);

    private GitHubImportResult.Imported importSelected(String... names) {
        return (GitHubImportResult.Imported) importer.importSelected(List.of(names));
    }

    @Nested
    @DisplayName("Listing")
    class Listing {

        @Test
        @DisplayName("lists the account's repositories so the user can choose")
        void lists() {
            account.save(GitHubFixtures.USER, "");

            GitHubListResult result = importer.list();

            assertThat(((GitHubListResult.Listed) result).repositories()).extracting(RepositorySummary::fullName)
                    .containsExactly("jreyes-dev/alpha", "jreyes-dev/beta", "jreyes-dev/gamma");
        }

        @Test
        @DisplayName("needs a user name first")
        void needsAccount() {
            assertThat(importer.list())
                    .isEqualTo(new GitHubListResult.Failed("Add your GitHub user name in Settings first"));
            assertThat(gateway.calls()).isEmpty();
        }

        @Test
        @DisplayName("says when GitHub cannot be reached")
        void offline() {
            account.save(GitHubFixtures.USER, "");
            gateway.offline();

            assertThat(importer.list()).isEqualTo(
                    new GitHubListResult.Failed("GitHub cannot be reached. Check the internet connection."));
        }
    }

    @Nested
    @DisplayName("Scenario: only selected GitHub repositories are read")
    class Selected {

        @Test
        @DisplayName("evidence comes from alpha and gamma, and no request is made for beta")
        void onlySelected() {
            account.save(GitHubFixtures.USER, GitHubFixtures.TOKEN);

            GitHubImportResult.Imported result = importSelected("jreyes-dev/alpha", "jreyes-dev/gamma");

            assertThat(result.added()).extracting(item -> item.source().display()).containsOnly(
                    "GitHub repository jreyes-dev/alpha", "GitHub repository jreyes-dev/gamma");
            assertThat(gateway.requestedUris()).isNotEmpty().noneMatch(uri -> uri.contains("/beta"));
        }

        @Test
        @Tag("SRS-10")
        @DisplayName("every item is Inferred, with the repository as its source")
        void inferredWithSource() {
            account.save(GitHubFixtures.USER, "");

            GitHubImportResult.Imported result = importSelected("jreyes-dev/alpha");

            assertThat(result.added()).isNotEmpty().allSatisfy(item -> {
                assertThat(item.status()).isEqualTo(EvidenceStatus.INFERRED);
                assertThat(item.source()).isEqualTo(EvidenceSource.repository("jreyes-dev/alpha"));
            });
            assertThat(evidence.findAll()).containsExactlyElementsOf(result.added());
        }

        @Test
        @DisplayName("importing again adds nothing twice")
        void again() {
            account.save(GitHubFixtures.USER, "");
            importSelected("jreyes-dev/alpha");

            GitHubImportResult.Imported again = importSelected("jreyes-dev/alpha");

            assertThat(again.added()).isEmpty();
            assertThat(again.alreadyPresent()).isEqualTo(3);
        }

        @Test
        @DisplayName("a repository that fails is reported, and the others are still imported")
        void oneFails() {
            account.save(GitHubFixtures.USER, "");

            GitHubImportResult.Imported result = importSelected("jreyes-dev/missing", "jreyes-dev/gamma");

            assertThat(result.failures()).containsExactly(
                    "jreyes-dev/missing: the repository was not found, or the token cannot read it");
            assertThat(result.added()).extracting(EvidenceItem::text).contains("Kotlin");
        }

        @Test
        @DisplayName("nothing is requested without a user name")
        void needsAccount() {
            assertThat(importer.importSelected(List.of("jreyes-dev/alpha")))
                    .isEqualTo(new GitHubImportResult.Failed("Add your GitHub user name in Settings first"));
            assertThat(gateway.calls()).isEmpty();
        }
    }
}
