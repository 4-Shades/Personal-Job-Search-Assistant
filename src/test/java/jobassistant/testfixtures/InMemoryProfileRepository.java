package jobassistant.testfixtures;

import jobassistant.app.port.ProfileRepository;
import jobassistant.domain.profile.CandidateProfile;

/** The profile kept in memory. */
public final class InMemoryProfileRepository implements ProfileRepository {

    private volatile CandidateProfile profile = CandidateProfile.empty();

    @Override
    public CandidateProfile load() {
        return profile;
    }

    @Override
    public void save(CandidateProfile newProfile) {
        profile = newProfile;
    }
}
