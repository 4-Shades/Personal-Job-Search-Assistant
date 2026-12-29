package jobassistant.infra.persistence;

import java.net.URI;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import jobassistant.app.port.JobRepository;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;

/**
 * Jobs in the {@code job} table and their requirements in {@code job_requirement}. Saving a job
 * replaces its requirements in the same transaction. A NULL column means not stated (SRS-22).
 * {@code normalized_url} holds {@link Job#normalizedUrl()}; its unique constraint and the one on
 * source and source identifier back deduplication (SRS-18, V12).
 */
public final class JdbcJobRepository implements JobRepository {

    private static final String JOB_COLUMNS = "id, source, source_job_id, company, position_title, location,"
            + " url, description, work_arrangement, minimum_years, deadline, posted_on, discovered_at, analysis_state";

    private final JdbcTransactions transactions;

    public JdbcJobRepository(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public void save(Job job) {
        Objects.requireNonNull(job, "job");
        Jdbc.run(() -> {
            int updated;
            try (PreparedStatement update = transactions.connection().prepareStatement("""
                    UPDATE job SET source = ?, source_job_id = ?, company = ?, position_title = ?, location = ?,
                        url = ?, description = ?, work_arrangement = ?, minimum_years = ?, deadline = ?,
                        posted_on = ?, discovered_at = ?, analysis_state = ?, normalized_url = ?
                    WHERE id = ?
                    """)) {
                bind(update, job);
                update.setObject(15, job.id().value());
                updated = update.executeUpdate();
            }
            if (updated == 0) {
                try (PreparedStatement insert = transactions.connection().prepareStatement("""
                        INSERT INTO job (source, source_job_id, company, position_title, location, url, description,
                            work_arrangement, minimum_years, deadline, posted_on, discovered_at, analysis_state,
                            normalized_url, id)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """)) {
                    bind(insert, job);
                    insert.setObject(15, job.id().value());
                    insert.executeUpdate();
                }
            }
            try (PreparedStatement delete = transactions.connection().prepareStatement(
                    "DELETE FROM job_requirement WHERE job_id = ?")) {
                delete.setObject(1, job.id().value());
                delete.executeUpdate();
            }
            try (PreparedStatement insert = transactions.connection().prepareStatement("""
                    INSERT INTO job_requirement (id, job_id, category, required, requirement_text, sort_order)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """)) {
                List<JobRequirement> requirements = job.requirements();
                for (int order = 0; order < requirements.size(); order++) {
                    JobRequirement requirement = requirements.get(order);
                    insert.setObject(1, UUID.randomUUID());
                    insert.setObject(2, job.id().value());
                    insert.setString(3, requirement.category().name());
                    insert.setBoolean(4, requirement.required());
                    insert.setString(5, requirement.text());
                    insert.setInt(6, order);
                    insert.addBatch();
                }
                insert.executeBatch();
            }
        });
    }

    @Override
    public Optional<Job> findById(JobId id) {
        Objects.requireNonNull(id, "id");
        return Jdbc.call(() -> {
            List<Job.Builder> jobs;
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT " + JOB_COLUMNS + " FROM job WHERE id = ?")) {
                select.setObject(1, id.value());
                jobs = readJobs(select);
            }
            if (jobs.isEmpty()) {
                return Optional.empty();
            }
            Map<UUID, List<JobRequirement>> requirements;
            try (PreparedStatement select = transactions.connection().prepareStatement("""
                    SELECT job_id, category, required, requirement_text FROM job_requirement
                    WHERE job_id = ? ORDER BY sort_order
                    """)) {
                select.setObject(1, id.value());
                requirements = readRequirements(select);
            }
            return Optional.of(jobs.getFirst().requirements(requirements.getOrDefault(id.value(), List.of())).build());
        });
    }

    @Override
    public List<Job> findAll() {
        return Jdbc.call(() -> {
            List<Job.Builder> jobs;
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT " + JOB_COLUMNS + " FROM job ORDER BY discovered_at, id")) {
                jobs = readJobs(select);
            }
            Map<UUID, List<JobRequirement>> requirements;
            try (PreparedStatement select = transactions.connection().prepareStatement("""
                    SELECT job_id, category, required, requirement_text FROM job_requirement
                    ORDER BY job_id, sort_order
                    """)) {
                requirements = readRequirements(select);
            }
            List<Job> result = new ArrayList<>(jobs.size());
            for (Job.Builder job : jobs) {
                result.add(job.requirements(requirements.getOrDefault(job.build().id().value(), List.of())).build());
            }
            return result;
        });
    }

    @Override
    public void delete(JobId id) {
        Objects.requireNonNull(id, "id");
        Jdbc.run(() -> {
            try (PreparedStatement delete = transactions.connection().prepareStatement("DELETE FROM job WHERE id = ?")) {
                delete.setObject(1, id.value());
                delete.executeUpdate();
            }
        });
    }

    /** Parameters 1 to 14, in the order of the UPDATE and INSERT statements. */
    private static void bind(PreparedStatement statement, Job job) throws SQLException {
        statement.setString(1, job.source());
        statement.setString(2, job.sourceJobId().orElse(null));
        statement.setString(3, job.company().orElse(null));
        statement.setString(4, job.title().orElse(null));
        statement.setString(5, job.location().orElse(null));
        statement.setString(6, job.url().map(URI::toString).orElse(null));
        statement.setString(7, job.description());
        statement.setString(8, job.arrangement().name());
        if (job.minimumYears().isPresent()) {
            statement.setInt(9, job.minimumYears().getAsInt());
        } else {
            statement.setNull(9, Types.INTEGER);
        }
        statement.setObject(10, job.deadline().orElse(null), Types.DATE);
        statement.setObject(11, job.postedOn().orElse(null), Types.DATE);
        statement.setObject(12, Jdbc.utc(job.discoveredAt()));
        statement.setString(13, job.analysisState().name());
        statement.setString(14, job.normalizedUrl().orElse(null));
    }

    private static List<Job.Builder> readJobs(PreparedStatement select) throws SQLException {
        List<Job.Builder> jobs = new ArrayList<>();
        try (ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                int years = rows.getInt("minimum_years");
                OptionalInt minimumYears = rows.wasNull() ? OptionalInt.empty() : OptionalInt.of(years);
                String url = rows.getString("url");
                jobs.add(Job.builder()
                        .id(new JobId(rows.getObject("id", UUID.class)))
                        .source(rows.getString("source"))
                        .sourceJobId(rows.getString("source_job_id"))
                        .company(rows.getString("company"))
                        .title(rows.getString("position_title"))
                        .location(rows.getString("location"))
                        .url(url == null ? null : URI.create(url))
                        .description(rows.getString("description"))
                        .arrangement(WorkArrangement.valueOf(rows.getString("work_arrangement")))
                        .minimumYears(minimumYears)
                        .deadline(rows.getObject("deadline", LocalDate.class))
                        .postedOn(rows.getObject("posted_on", LocalDate.class))
                        .discoveredAt(Jdbc.instant(rows.getObject("discovered_at", OffsetDateTime.class)))
                        .analysisState(AnalysisState.valueOf(rows.getString("analysis_state"))));
            }
        }
        return jobs;
    }

    private static Map<UUID, List<JobRequirement>> readRequirements(PreparedStatement select) throws SQLException {
        Map<UUID, List<JobRequirement>> byJob = new HashMap<>();
        try (ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                byJob.computeIfAbsent(rows.getObject("job_id", UUID.class), key -> new ArrayList<>())
                        .add(new JobRequirement(
                                RequirementCategory.valueOf(rows.getString("category")),
                                rows.getBoolean("required"),
                                rows.getString("requirement_text")));
            }
        }
        return byJob;
    }
}
