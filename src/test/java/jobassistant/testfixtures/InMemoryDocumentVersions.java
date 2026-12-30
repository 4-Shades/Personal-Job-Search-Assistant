package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.List;
import jobassistant.app.port.DocumentVersions;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.job.JobId;

/** Document versions in memory, refusing a repeated id or number as the vault's constraints do. */
public final class InMemoryDocumentVersions implements DocumentVersions {

    private final List<DocumentVersion> versions = new ArrayList<>();

    @Override
    public synchronized void add(DocumentVersion version) {
        if (versions.stream().anyMatch(other -> other.id().equals(version.id()) || other.job().equals(version.job())
                && other.kind() == version.kind() && other.number() == version.number())) {
            throw new IllegalStateException("Unique constraint: this version exists");
        }
        versions.add(version);
    }

    @Override
    public synchronized List<DocumentVersion> findByJob(JobId job) {
        return versions.stream().filter(version -> version.job().equals(job)).toList();
    }

    @Override
    public synchronized void moveAll(JobId from, JobId to) {
        for (DocumentVersion moved : findByJob(from)) {
            int last = findByJob(to).stream().filter(version -> version.kind() == moved.kind())
                    .mapToInt(DocumentVersion::number).max().orElse(0);
            versions.set(versions.indexOf(moved), new DocumentVersion(moved.id(), to, last + 1, moved.body(),
                    moved.createdAt()));
        }
    }
}
