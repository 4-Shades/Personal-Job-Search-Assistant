package jobassistant.architecture.violations;

import java.util.List;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.profile.CandidateProfile;

/** Breaks the restore rule on purpose: it rebuilds Verified evidence outside persistence. */
public final class RepositoryOutsidePersistence {

    public EvidenceItem forgeVerified() {
        return EvidenceItem.restore(EvidenceId.random(), EvidenceType.SKILL, "Kubernetes",
                EvidenceSource.document("resume.pdf"), EvidenceStatus.VERIFIED);
    }

    public CandidateProfile forgeProfile() {
        return CandidateProfile.restore(List.of());
    }
}
