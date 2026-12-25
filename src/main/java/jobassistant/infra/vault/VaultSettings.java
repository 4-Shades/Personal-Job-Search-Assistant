package jobassistant.infra.vault;

import java.util.List;

/**
 * How a vault is created and opened.
 *
 * @param kdfIterations      PBKDF2 iterations for a new vault. An existing vault uses the
 *                           count in its header
 * @param migrationLocations Flyway locations of the schema migrations
 */
public record VaultSettings(int kdfIterations, List<String> migrationLocations) {

    /** OWASP's 2023 recommendation for PBKDF2-HMAC-SHA256. */
    public static final int DEFAULT_KDF_ITERATIONS = 600_000;

    public static final String MIGRATIONS = "classpath:db/migration";

    public VaultSettings {
        if (kdfIterations < 1) {
            throw new IllegalArgumentException("The iteration count must be at least 1");
        }
        migrationLocations = List.copyOf(migrationLocations);
        if (migrationLocations.isEmpty()) {
            throw new IllegalArgumentException("At least one migration location is needed");
        }
    }

    public static VaultSettings defaults() {
        return new VaultSettings(DEFAULT_KDF_ITERATIONS, List.of(MIGRATIONS));
    }

    public VaultSettings withKdfIterations(int iterations) {
        return new VaultSettings(iterations, migrationLocations);
    }

    public VaultSettings withMigrationLocations(String... locations) {
        return new VaultSettings(kdfIterations, List.of(locations));
    }
}
