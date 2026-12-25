package jobassistant.infra.vault;

import static jobassistant.infra.vault.TestVaults.passphrase;
import static jobassistant.infra.vault.TestVaults.settings;
import static jobassistant.infra.vault.TestVaults.tableExists;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The first schema (SRS 2.5): profile, evidence item, job and job requirement. */
@Tag("integration")
@DisplayName("First schema")
class SchemaIT {

    @TempDir
    Path folder;

    private H2Vault vault;

    @BeforeEach
    void open() {
        vault = H2Vault.create(folder, passphrase(), settings());
    }

    @AfterEach
    void close() {
        vault.close();
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = vault.dataSource().getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private long count(String table) throws SQLException {
        try (Connection connection = vault.dataSource().getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    @Test
    @DisplayName("has the profile, evidence, job and requirement tables")
    void hasTables() {
        assertThat(java.util.List.of("candidate_contact", "target_role", "target_location",
                "profile_employment", "profile_education", "profile_certification",
                "evidence_item", "job", "job_requirement"))
                .allSatisfy(table -> assertThat(tableExists(vault.dataSource(), table)).as(table).isTrue());
    }

    @Test
    @Tag("SRS-9")
    @DisplayName("an evidence item without a source or status is refused")
    void evidenceNeedsSourceAndStatus() {
        assertThatThrownBy(() -> execute("""
                INSERT INTO evidence_item (id, item_type, item_text, source_kind, created_at, updated_at)
                VALUES (RANDOM_UUID(), 'SKILL', 'Docker', 'DOCUMENT', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """)).isInstanceOf(SQLException.class);
    }

    @Test
    @Tag("SRS-10")
    @DisplayName("an item entered by the user must be Verified, and a derived item must name its file")
    void evidenceSourceRules() {
        assertThatThrownBy(() -> execute("""
                INSERT INTO evidence_item
                    (id, item_type, item_text, source_kind, source_name, status, created_at, updated_at)
                VALUES (RANDOM_UUID(), 'SKILL', 'Docker', 'USER', NULL, 'INFERRED',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """)).isInstanceOf(SQLException.class).hasMessageContaining("EVIDENCE_USER_IS_VERIFIED");
        assertThatThrownBy(() -> execute("""
                INSERT INTO evidence_item
                    (id, item_type, item_text, source_kind, source_name, status, created_at, updated_at)
                VALUES (RANDOM_UUID(), 'SKILL', 'Docker', 'DOCUMENT', NULL, 'INFERRED',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """)).isInstanceOf(SQLException.class).hasMessageContaining("EVIDENCE_SOURCE_NAME");
    }

    @Test
    @Tag("SRS-22")
    @DisplayName("a job with no stated arrangement is recorded as NOT_STATED")
    void arrangementDefaultsToNotStated() throws SQLException {
        execute("""
                INSERT INTO job (id, source, company, position_title, description, discovered_at)
                VALUES (RANDOM_UUID(), 'Pasted', 'Acme Corp', 'Backend Developer', 'text', CURRENT_TIMESTAMP)
                """);

        try (Connection connection = vault.dataSource().getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT work_arrangement FROM job")) {
            rows.next();
            assertThat(rows.getString(1)).isEqualTo("NOT_STATED");
        }
    }

    @Test
    @DisplayName("deleting a job deletes its requirements")
    void requirementsFollowTheirJob() throws SQLException {
        execute("""
                INSERT INTO job (id, source, company, position_title, description, discovered_at)
                VALUES ('00000000-0000-0000-0000-000000000001', 'Pasted', 'Acme Corp', 'Backend Developer',
                        'text', CURRENT_TIMESTAMP)
                """);
        execute("""
                INSERT INTO job_requirement (id, job_id, category, required, requirement_text, sort_order)
                VALUES (RANDOM_UUID(), '00000000-0000-0000-0000-000000000001', 'SKILL', TRUE, 'Java', 0)
                """);

        execute("DELETE FROM job");

        assertThat(count("job_requirement")).isZero();
    }

    @Test
    @Tag("SRS-18")
    @DisplayName("two jobs with the same normalized URL are refused")
    void normalizedUrlIsUnique() throws SQLException {
        String insert = """
                INSERT INTO job (id, source, company, position_title, description, discovered_at, normalized_url)
                VALUES (RANDOM_UUID(), 'Pasted', 'Acme Corp', 'Backend Developer', 'text', CURRENT_TIMESTAMP,
                        'https://jobs.example.com/1')
                """;
        execute(insert);

        assertThatThrownBy(() -> execute(insert)).isInstanceOf(SQLException.class);
    }
}
