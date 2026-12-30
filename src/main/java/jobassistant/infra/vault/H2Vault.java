package jobassistant.infra.vault;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Optional;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationInfoService;
import org.h2.jdbcx.JdbcDataSource;

/**
 * The encrypted H2 database in the data folder (SRS-58, SRS-79, SRS-80).
 *
 * <p>The data folder holds {@value #DATABASE_FILE}, encrypted with AES, and {@value #HEADER_FILE},
 * which says how to derive the keys from the passphrase and holds no secret. Migration backups
 * go to {@value #BACKUP_FOLDER}. {@link VaultLock} keeps an empty lock file there too. Nothing is written outside the data folder: the H2 trace file
 * is turned off, because it can hold SQL text in the clear.
 *
 * <p>While the vault is open, one connection is held so the database stays open between uses.
 * Do not use {@link #dataSource()} after {@link #close()}.
 */
public final class H2Vault implements AutoCloseable {

    public static final String DATABASE_FILE = "vault.mv.db";
    public static final String HEADER_FILE = "vault.properties";
    public static final String BACKUP_FOLDER = "backups";

    private static final String DATABASE_NAME = "vault";
    private static final String USER = "VAULT";
    private static final int SALT_BYTES = 16;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter BACKUP_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final LockableDataSource dataSource;
    private final Connection keeper;
    private final VaultLock lock;
    private final String schemaVersion;
    private final Optional<Path> migrationBackup;
    private boolean closed;

    private H2Vault(VaultLock lock, JdbcDataSource dataSource, String schemaVersion,
            Optional<Path> migrationBackup) {
        this.lock = lock;
        this.dataSource = new LockableDataSource(dataSource);
        this.schemaVersion = schemaVersion;
        this.migrationBackup = migrationBackup;
        try {
            this.keeper = dataSource.getConnection();
        } catch (SQLException e) {
            throw new VaultException("The vault could not be opened", e);
        }
    }

    /** True when the folder holds both the header and the database. */
    public static boolean exists(Path folder) {
        return Files.isRegularFile(folder.resolve(HEADER_FILE)) && Files.isRegularFile(folder.resolve(DATABASE_FILE));
    }

    /** Creates a vault in the data folder, which must not hold one already. The passphrase is not kept. */
    public static H2Vault create(Path folder, char[] passphrase, VaultSettings settings) {
        Objects.requireNonNull(folder, "folder");
        Objects.requireNonNull(settings, "settings");
        Path header = folder.resolve(HEADER_FILE);
        Path database = folder.resolve(DATABASE_FILE);
        if (Files.exists(header) || Files.exists(database)) {
            throw new VaultException("A vault already exists in " + folder);
        }
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            throw new VaultException("The data folder " + folder + " cannot be created", e);
        }

        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        PassphraseKeys keys = PassphraseKeys.derive(passphrase, salt, settings.kdfIterations());
        VaultLock lock = VaultLock.take(folder);
        try {
            JdbcDataSource dataSource = dataSource(folder, keys, false);
            Flyway flyway = flyway(dataSource, settings);
            flyway.migrate();
            String version = currentVersion(flyway.info());
            new VaultHeader(settings.kdfIterations(), salt, keys.verifier()).write(header);
            return new H2Vault(lock, dataSource, version, Optional.empty());
        } catch (RuntimeException e) {
            deleteQuietly(database);
            deleteQuietly(header);
            lock.close();
            throw e instanceof VaultException vault ? vault : new VaultException("The vault could not be created", e);
        } finally {
            keys.destroy();
        }
    }

    /**
     * Opens the vault in the data folder. A wrong passphrase is refused before the database file
     * is opened. Pending migrations are applied after copying the database to
     * {@value #BACKUP_FOLDER}; if one fails, the vault is put back from that copy.
     *
     * @throws jobassistant.app.port.VaultInUseException if it is open already, here or in another process
     */
    public static H2Vault open(Path folder, char[] passphrase, VaultSettings settings) {
        Objects.requireNonNull(folder, "folder");
        Objects.requireNonNull(settings, "settings");
        if (!exists(folder)) {
            throw new VaultNotFoundException(folder);
        }
        // Before anything is read: the other process may be in the middle of an upgrade.
        VaultLock lock = VaultLock.take(folder);
        try {
            return open(folder, passphrase, settings, lock);
        } catch (RuntimeException e) {
            lock.close();
            throw e;
        }
    }

    private static H2Vault open(Path folder, char[] passphrase, VaultSettings settings, VaultLock lock) {
        VaultHeader header = VaultHeader.read(folder.resolve(HEADER_FILE));
        PassphraseKeys keys = PassphraseKeys.derive(passphrase, header.salt(), header.iterations());
        try {
            if (!keys.matches(header.verifier())) {
                throw new WrongPassphraseException();
            }
            JdbcDataSource dataSource = dataSource(folder, keys, true);
            Flyway flyway = flyway(dataSource, settings);
            Optional<Path> backup = Optional.empty();
            try {
                MigrationInfoService info = flyway.info();
                if (info.pending().length > 0) {
                    backup = Optional.of(backUp(folder, dataSource, currentVersion(info)));
                    migrateOrRestore(folder, dataSource, flyway, backup.get());
                }
                return new H2Vault(lock, dataSource, currentVersion(flyway.info()), backup);
            } catch (FlywayException e) {
                throw new VaultException("The vault could not be opened", e);
            }
        } finally {
            keys.destroy();
        }
    }

    public DataSource dataSource() {
        return dataSource;
    }

    /** The Flyway version of the schema, such as {@code 1}. */
    public String schemaVersion() {
        return schemaVersion;
    }

    /** The copy taken before migrating when this vault was opened, if a migration ran. */
    public Optional<Path> migrationBackup() {
        return migrationBackup;
    }

    /** Closes the database, so the file is complete and no longer locked. */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        dataSource.lock();
        try (keeper; Statement statement = keeper.createStatement()) {
            statement.execute("SHUTDOWN");
        } catch (SQLException e) {
            throw new VaultException("The vault could not be closed", e);
        } finally {
            lock.close();
        }
    }

    private static JdbcDataSource dataSource(Path folder, PassphraseKeys keys, boolean mustExist) {
        String path = folder.resolve(DATABASE_NAME).toAbsolutePath().toString().replace('\\', '/');
        JdbcDataSource dataSource = new JdbcDataSource();
        // WRITE_DELAY=0: write each commit to the file at once. With H2's default delay, commits
        // made in the last moment before a crash were lost (CrashConsistencyIT, decision 0004).
        dataSource.setURL("jdbc:h2:file:" + path + ";CIPHER=AES;TRACE_LEVEL_FILE=0;WRITE_DELAY=0"
                + (mustExist ? ";IFEXISTS=TRUE" : ""));
        dataSource.setUser(USER);
        dataSource.setPasswordChars(keys.h2Password());
        return dataSource;
    }

    private static Flyway flyway(DataSource dataSource, VaultSettings settings) {
        return Flyway.configure()
                .dataSource(dataSource)
                .locations(settings.migrationLocations().toArray(String[]::new))
                .failOnMissingLocations(true)
                .cleanDisabled(true)
                .load();
    }

    private static String currentVersion(MigrationInfoService info) {
        MigrationInfo current = info.current();
        return current == null ? "0" : current.getVersion().getVersion();
    }

    /** SRS-80: copy the closed database file before any migration runs. */
    private static Path backUp(Path folder, DataSource dataSource, String version) {
        shutdown(dataSource);
        try {
            Path backups = Files.createDirectories(folder.resolve(BACKUP_FOLDER));
            String stem = "vault-v" + version + "-" + LocalDateTime.now().format(BACKUP_TIME);
            Path backup = backups.resolve(stem + ".mv.db");
            for (int n = 2; Files.exists(backup); n++) {
                backup = backups.resolve(stem + "-" + n + ".mv.db");
            }
            Files.copy(folder.resolve(DATABASE_FILE), backup, StandardCopyOption.COPY_ATTRIBUTES);
            return backup;
        } catch (IOException e) {
            throw new VaultException("The database could not be backed up before the upgrade", e);
        }
    }

    private static void migrateOrRestore(Path folder, DataSource dataSource, Flyway flyway, Path backup) {
        try {
            flyway.migrate();
        } catch (FlywayException e) {
            shutdown(dataSource);
            try {
                Files.copy(backup, folder.resolve(DATABASE_FILE), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException restoreFailure) {
                e.addSuppressed(restoreFailure);
            }
            throw new VaultUpgradeFailedException(backup, e);
        }
    }

    /** Closes the database even if another connection is still open, so the file can be copied. */
    private static void shutdown(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("SHUTDOWN");
        } catch (SQLException e) {
            throw new VaultException("The vault could not be closed", e);
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // Best effort: the original failure is the one to report.
        }
    }
}
