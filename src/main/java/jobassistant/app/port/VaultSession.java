package jobassistant.app.port;

import java.nio.file.Path;
import java.util.Optional;
import jobassistant.domain.application.Approvals;

/** An unlocked vault and its repositories. Closing it locks the vault again. */
public interface VaultSession extends AutoCloseable {

    Path dataFolder();

    Transactions transactions();

    SettingsRepository settings();

    EvidenceRepository evidence();

    ProfileRepository profile();

    JobRepository jobs();

    DuplicateReviews duplicates();

    SourceRepository sources();

    TargetsRepository targets();

    DocumentStore documents();

    /** Generated resumes and cover letters; {@link #documents} holds imported files. */
    DocumentVersions documentVersions();

    Applications applications();

    /** The user's approvals. Only the approval gate adds to them (SRS-46). */
    Approvals approvals();

    SubmissionLog submissionLog();

    CredentialStore credentials();

    WorkflowRuns workflowRuns();

    /** The copy taken before a schema upgrade during this unlock, if one ran (SRS-80). */
    Optional<Path> migrationBackup();

    @Override
    void close();
}
