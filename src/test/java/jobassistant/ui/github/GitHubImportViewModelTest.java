package jobassistant.ui.github;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import jobassistant.app.github.ImportRepositories;
import jobassistant.app.github.ManageGitHubAccount;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.testfixtures.GitHubFixtures;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryCredentialStore;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import jobassistant.testfixtures.RecordingHttpGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Choosing repositories to import (SRS-5). */
@Tag("unit")
@Tag("SRS-5")
@DisplayName("GitHub import view model")
class GitHubImportViewModelTest {

    private final RecordingHttpGateway gateway = GitHubFixtures.account();
    private final InMemoryEvidenceRepository evidence = new InMemoryEvidenceRepository();
    private final AtomicInteger imports = new AtomicInteger();
    private GitHubImportViewModel model;

    @BeforeEach
    void create() {
        ManageGitHubAccount account = new ManageGitHubAccount(new ImmediateTransactions(), new InMemoryCredentialStore());
        account.save(GitHubFixtures.USER, "");
        model = new GitHubImportViewModel(new ImportRepositories(new ImmediateTransactions(),
                new GitHubApiClient(gateway, Clock.systemUTC()), account, evidence), Runnable::run, Runnable::run,
                imports::incrementAndGet);
    }

    @Test
    @DisplayName("loading lists each repository, unticked, with its description and whether it is private")
    void loads() {
        model.loadRepositories();

        assertThat(model.repositories()).extracting(RepositoryChoice::label).containsExactly(
                "jreyes-dev/alpha: Inventory REST API",
                "jreyes-dev/beta (private): Private notes",
                "jreyes-dev/gamma");
        assertThat(model.repositories()).noneMatch(choice -> choice.selected().get());
    }

    @Test
    @DisplayName("importing reads only the ticked repositories and reports the result")
    void importsTicked() {
        model.loadRepositories();
        model.repositories().get(0).selected().set(true);
        model.repositories().get(2).selected().set(true);

        model.importSelected();

        assertThat(gateway.requestedUris()).noneMatch(uri -> uri.contains("/beta"));
        assertThat(model.message().get()).isEqualTo("Imported 5 items from 2 repositories as Inferred."
                + " Review them and confirm the ones that are true.");
        assertThat(imports).hasValue(1);
    }

    @Test
    @DisplayName("nothing ticked asks for a choice and requests nothing")
    void nothingTicked() {
        model.loadRepositories();
        int before = gateway.calls().size();

        model.importSelected();

        assertThat(model.message().get()).isEqualTo("Tick at least one repository");
        assertThat(gateway.calls()).hasSize(before);
    }

    @Test
    @DisplayName("a listing failure is shown")
    void listingFails() {
        gateway.offline();

        model.loadRepositories();

        assertThat(model.message().get()).isEqualTo("GitHub cannot be reached. Check the internet connection.");
        assertThat(model.busy().get()).isFalse();
    }
}
