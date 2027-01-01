package jobassistant.infra.persistence;

import static jobassistant.testfixtures.ListingBuilder.aListing;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Clock;
import jobassistant.app.jobs.IntakeOutcome;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.jobs.ManageJobs;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.Listing;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.UserEditFixture;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** V3: a listing imported twice is stored once, also across a lock and unlock, in the real vault. */
@Tag("integration")
@Tag("V3")
@Tag("SRS-18")
@Tag("SRS-19")
@DisplayName("Duplicate import in the vault")
class DuplicateImportIT {

    @TempDir
    Path folder;

    private final H2Vaults vaults = new H2Vaults(VaultFixture.settings());

    private static JobIntake intake(VaultSession session) {
        return new JobIntake(session.transactions(), session.jobs(), session.duplicates(), Clock.systemUTC());
    }

    @Test
    @DisplayName("V3: the same listing fetched again, after reopening the vault, keeps one record")
    void sameListingAcrossSessions() {
        Listing listing = aListing().source("Example RSS", "rss-991").url("https://jobs.example.com/123").build();
        try (VaultSession session = vaults.create(folder, VaultFixture.PASSPHRASE.toCharArray())) {
            assertThat(intake(session).accept(listing)).isInstanceOf(IntakeOutcome.Saved.class);
        }

        try (VaultSession session = vaults.open(folder, VaultFixture.PASSPHRASE.toCharArray())) {
            assertThat(intake(session).accept(listing)).isInstanceOf(IntakeOutcome.Duplicate.class);
            assertThat(intake(session).accept(Listing.pasted("https://jobs.example.com/123/", "Same job.", "", "", "",
                    ""))).isInstanceOf(IntakeOutcome.Duplicate.class);
            assertThat(session.transactions().inTransaction(session.jobs()::findAll)).hasSize(1);
        }
    }

    @Test
    @DisplayName("a merged possible duplicate stays merged when its listing is fetched again")
    void mergeHolds() {
        try (VaultSession session = vaults.create(folder, VaultFixture.PASSPHRASE.toCharArray())) {
            Job first = ((IntakeOutcome.Saved) intake(session).accept(aListing().url("https://a.example/1").build()))
                    .job();
            Listing other = aListing().source("Example RSS", "rss-9").url("https://b.example/9").build();
            Job second = ((IntakeOutcome.Saved) intake(session).accept(other)).job();
            ManageJobs manage = new ManageJobs(session.transactions(), session.jobs(), session.duplicates(),
                    session.documentVersions(), session.applications());

            manage.merge(second.id(), first.id(), UserEditFixture.token());

            assertThat(intake(session).accept(other)).isEqualTo(new IntakeOutcome.Duplicate(manage.all().getFirst()));
            assertThat(manage.all()).extracting(Job::id).containsExactly(first.id());
        }
    }
}
