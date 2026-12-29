package jobassistant.infra.vault;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import javax.sql.DataSource;

/** Helpers for the vault tests. Fast key stretching, and raw SQL until repositories exist. */
final class TestVaults {

    static final String PASSPHRASE = "correct horse";
    static final String WRONG_PASSPHRASE = "wrong horse";

    static final String PRODUCTION = "classpath:db/migration";

    /** The schema version of a vault created by the current application. */
    static final String CURRENT_VERSION = "3";

    static final String UPGRADE = "classpath:db/migration-test/upgrade";
    static final String FAILING = "classpath:db/migration-test/failing";

    private TestVaults() {
    }

    /** The current application, with fast key stretching. */
    static VaultSettings settings() {
        return VaultSettings.defaults().withKdfIterations(1_000);
    }

    /** A newer application, with one more migration than production. */
    static VaultSettings newerSettings() {
        return settings().withMigrationLocations(PRODUCTION, UPGRADE);
    }

    /** A newer application whose next migration fails halfway. */
    static VaultSettings failingSettings() {
        return settings().withMigrationLocations(PRODUCTION, FAILING);
    }

    static char[] passphrase() {
        return PASSPHRASE.toCharArray();
    }

    static char[] wrongPassphrase() {
        return WRONG_PASSPHRASE.toCharArray();
    }

    static void insertEvidence(DataSource dataSource, String text) {
        String sql = """
                INSERT INTO evidence_item
                    (id, item_type, item_text, source_kind, source_name, status, created_at, updated_at)
                VALUES (?, 'SKILL', ?, 'DOCUMENT', 'resume.pdf', 'INFERRED', ?, ?)
                """;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            OffsetDateTime now = OffsetDateTime.now();
            statement.setObject(1, UUID.randomUUID());
            statement.setString(2, text);
            statement.setObject(3, now);
            statement.setObject(4, now);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<String> evidenceTexts(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT item_text FROM evidence_item ORDER BY item_text");
                ResultSet rows = statement.executeQuery()) {
            List<String> texts = new ArrayList<>();
            while (rows.next()) {
                texts.add(rows.getString(1));
            }
            return texts;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean tableExists(DataSource dataSource, String table) {
        try (Connection connection = dataSource.getConnection();
                ResultSet rows = connection.getMetaData().getTables(null, "PUBLIC", table.toUpperCase(), null)) {
            return rows.next();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean columnExists(DataSource dataSource, String table, String column) {
        try (Connection connection = dataSource.getConnection();
                ResultSet rows = connection.getMetaData().getColumns(
                        null, "PUBLIC", table.toUpperCase(), column.toUpperCase())) {
            return rows.next();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Every file under the folder, by relative path, with a hash of its bytes. */
    static Map<String, String> snapshot(Path folder) {
        try (Stream<Path> files = Files.walk(folder)) {
            Map<String, String> result = new TreeMap<>();
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                result.put(folder.relativize(file).toString(), sha256(Files.readAllBytes(file)));
            }
            return result;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Files under the folder whose bytes contain the phrase as UTF-8, UTF-16LE or UTF-16BE. */
    static List<Path> filesContaining(Path folder, String phrase) {
        List<byte[]> needles = List.of(
                phrase.getBytes(StandardCharsets.UTF_8),
                phrase.getBytes(StandardCharsets.UTF_16LE),
                phrase.getBytes(StandardCharsets.UTF_16BE));
        try (Stream<Path> files = Files.walk(folder)) {
            List<Path> found = new ArrayList<>();
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                byte[] bytes = Files.readAllBytes(file);
                if (needles.stream().anyMatch(needle -> indexOf(bytes, needle) >= 0)) {
                    found.add(file);
                }
            }
            return found;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A data folder holding the header and the given backup as its database, to open it alone. */
    static Path folderWithBackup(Path vaultFolder, Path backup, Path target) {
        try {
            Files.createDirectories(target);
            Files.copy(vaultFolder.resolve(H2Vault.HEADER_FILE), target.resolve(H2Vault.HEADER_FILE));
            Files.copy(backup, target.resolve(H2Vault.DATABASE_FILE));
            return target;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
