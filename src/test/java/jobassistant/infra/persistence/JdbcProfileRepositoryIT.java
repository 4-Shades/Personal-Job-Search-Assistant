package jobassistant.infra.persistence;

import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.YearMonth;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.UserEditFixture;
import jobassistant.testfixtures.VaultFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The structured profile fields survive a save and load unchanged (SRS-12). */
@Tag("integration")
@Tag("SRS-12")
@DisplayName("Profile repository")
class JdbcProfileRepositoryIT {

    private static final Employment ACME = Employment.between(
            "Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3));
    private static final Employment CURRENT = Employment.ongoing("Beta Inc", "Developer", YearMonth.of(2026, 4));
    private static final Education DEGREE = Education.between(
            "State University", "BS Computer Science", YearMonth.of(2021, 8), YearMonth.of(2025, 5));
    private static final Certification CCNA = Certification.expiring(
            "CCNA", "Cisco", YearMonth.of(2026, 1), YearMonth.of(2029, 1));

    @TempDir
    Path folder;

    private H2Vault vault;
    private JdbcTransactions transactions;
    private JdbcProfileRepository repository;

    @BeforeEach
    void open() {
        vault = VaultFixture.create(folder);
        transactions = new JdbcTransactions(vault.dataSource());
        repository = new JdbcProfileRepository(transactions);
    }

    @AfterEach
    void close() {
        vault.close();
    }

    private CandidateProfile load() {
        return transactions.inTransaction(repository::load);
    }

    @Test
    @DisplayName("a new vault has an empty profile")
    void emptyAtFirst() {
        assertThat(load()).isEqualTo(CandidateProfile.empty());
    }

    @Test
    @DisplayName("employments, education and certifications are loaded as saved, in the same order")
    void roundTrip() {
        CandidateProfile profile = aProfile().employment(CURRENT).education(DEGREE).employment(ACME)
                .certification(CCNA).build();

        transactions.run(() -> repository.save(profile));

        assertThat(load()).isEqualTo(profile);
        assertThat(load().fields()).containsExactly(CURRENT, DEGREE, ACME, CCNA);
        assertThat(load().employments()).containsExactly(CURRENT, ACME);
    }

    @Test
    @DisplayName("saving a changed profile replaces the stored one")
    void saveReplaces() {
        CandidateProfile profile = aProfile().employment(ACME).certification(CCNA).build();
        transactions.run(() -> repository.save(profile));

        CandidateProfile changed = profile.remove(CCNA, UserEditFixture.token());
        transactions.run(() -> repository.save(changed));

        assertThat(load()).isEqualTo(changed);
        assertThat(load().certifications()).isEmpty();
    }

    @Test
    @Tag("SRS-42")
    @DisplayName("contact details are empty at first, come back as saved, and are replaced by the next save")
    void contact() {
        assertThat(transactions.inTransaction(repository::loadContact)).isEqualTo(ContactDetails.none());
        ContactDetails later = new ContactDetails("Juan Dela Cruz", "juan@example.com", "", "Peñafrancia");

        transactions.run(() -> repository.saveContact(new ContactDetails("Juan", "", "0900", "")));
        transactions.run(() -> repository.saveContact(later));

        assertThat(transactions.inTransaction(repository::loadContact)).isEqualTo(later);
    }
}
