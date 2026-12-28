package jobassistant.testfixtures;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.PassphraseRejectedException;
import jobassistant.app.port.ProfileRepository;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.app.port.UpgradeFailedException;
import jobassistant.app.port.VaultSession;
import jobassistant.app.port.Vaults;

/**
 * Vaults in memory: a passphrase and stored settings per folder. Only the settings repository
 * works; the other repositories are not needed by the setup tests.
 */
public final class FakeVaults implements Vaults {

    private final Map<Path, String> passphrases = new HashMap<>();
    private final Map<Path, InMemorySettings> settings = new HashMap<>();
    private Path failedUpgradeBackup;

    /** A vault that already exists in the folder. */
    public synchronized FakeVaults existing(Path folder, String passphrase) {
        passphrases.put(folder, passphrase);
        settings.put(folder, new InMemorySettings());
        return this;
    }

    /** The next open fails its upgrade, with this backup. */
    public synchronized void failUpgrade(Path backup) {
        failedUpgradeBackup = backup;
    }

    @Override
    public synchronized boolean exists(Path folder) {
        return passphrases.containsKey(folder);
    }

    @Override
    public synchronized VaultSession create(Path folder, char[] passphrase) {
        if (exists(folder)) {
            throw new IllegalStateException("A vault already exists in " + folder);
        }
        existing(folder, new String(passphrase));
        return new Session(folder, settings.get(folder));
    }

    @Override
    public synchronized VaultSession open(Path folder, char[] passphrase) {
        if (!exists(folder)) {
            throw new IllegalStateException("No vault in " + folder);
        }
        if (!passphrases.get(folder).equals(new String(passphrase))) {
            throw new PassphraseRejectedException();
        }
        if (failedUpgradeBackup != null) {
            throw new UpgradeFailedException("The vault upgrade failed", failedUpgradeBackup);
        }
        return new Session(folder, settings.get(folder));
    }

    private static final class InMemorySettings implements SettingsRepository {

        private OllamaEndpoint endpoint = OllamaEndpoint.defaults();

        @Override
        public synchronized OllamaEndpoint ollamaEndpoint() {
            return endpoint;
        }

        @Override
        public synchronized void saveOllamaEndpoint(OllamaEndpoint newEndpoint) {
            endpoint = newEndpoint;
        }
    }

    private record Session(Path dataFolder, SettingsRepository settings) implements VaultSession {

        @Override
        public Transactions transactions() {
            return new ImmediateTransactions();
        }

        @Override
        public EvidenceRepository evidence() {
            throw new UnsupportedOperationException("Not needed by the setup tests");
        }

        @Override
        public ProfileRepository profile() {
            throw new UnsupportedOperationException("Not needed by the setup tests");
        }

        @Override
        public JobRepository jobs() {
            throw new UnsupportedOperationException("Not needed by the setup tests");
        }

        @Override
        public Optional<Path> migrationBackup() {
            return Optional.empty();
        }

        @Override
        public void close() {
        }
    }
}
