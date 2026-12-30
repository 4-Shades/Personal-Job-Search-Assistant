package jobassistant.infra.vault;

import static jobassistant.infra.vault.TestVaults.passphrase;
import static jobassistant.infra.vault.TestVaults.settings;
import static jobassistant.infra.vault.TestVaults.wrongPassphrase;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import jobassistant.app.port.SkipNotice;
import jobassistant.app.port.VaultInUseException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** One writer at a time (SRS-63, A9). Two processes: {@code HeadlessRunIT}. */
@Tag("integration")
@Tag("SRS-63")
@Tag("V12")
@DisplayName("The lock on the vault")
class VaultLockIT {

    @TempDir
    Path folder;

    @Test
    @DisplayName("an open vault cannot be opened again, whatever the passphrase, until it is closed")
    void oneAtATime() {
        try (H2Vault open = H2Vault.create(folder, passphrase(), settings())) {
            assertThatThrownBy(() -> H2Vault.open(folder, passphrase(), settings()))
                    .isInstanceOf(VaultInUseException.class);
            assertThatThrownBy(() -> H2Vault.open(folder, wrongPassphrase(), settings()))
                    .isInstanceOf(VaultInUseException.class);
            assertThat(TestVaults.evidenceTexts(open.dataSource())).isEmpty();
        }
        H2Vault.open(folder, passphrase(), settings()).close();
    }

    @Test
    @DisplayName("a refused passphrase and a failed upgrade give the lock back")
    void givenBack() {
        H2Vault.create(folder, passphrase(), settings()).close();

        assertThatThrownBy(() -> H2Vault.open(folder, wrongPassphrase(), settings()))
                .isInstanceOf(WrongPassphraseException.class);
        assertThatThrownBy(() -> H2Vault.open(folder, passphrase(), TestVaults.failingSettings()))
                .isInstanceOf(VaultUpgradeFailedException.class);

        H2Vault.open(folder, passphrase(), settings()).close();
    }

    @Test
    @DisplayName("notices of skipped runs are given once, in order, and other text in the file is ignored")
    void notices() throws Exception {
        FileSkipNotices notices = new FileSkipNotices();
        SkipNotice first = new SkipNotice(Instant.parse("2027-01-05T06:00:00Z"), SkipNotice.Reason.ALREADY_OPEN);
        SkipNotice second = new SkipNotice(Instant.parse("2027-01-05T07:00:00.123Z"), SkipNotice.Reason.NOT_UNLOCKED);
        assertThat(notices.take(folder)).isEmpty();

        notices.leave(folder, first);
        Files.writeString(folder.resolve(FileSkipNotices.FILE), "x\n2027 ALREADY_OPEN\n2027-01-05T06:00:00Z NONE\n",
                java.nio.file.StandardOpenOption.APPEND);
        notices.leave(folder, second);

        assertThat(notices.take(folder)).containsExactly(first, second);
        assertThat(notices.take(folder)).isEmpty();
        try (var files = Files.list(folder)) {
            assertThat(files).isEmpty();
        }
    }
}
