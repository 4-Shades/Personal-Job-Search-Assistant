package jobassistant.app.port;

import jobassistant.domain.profile.CandidateProfile;

/** The stored candidate profile (SRS-12). Use inside {@link Transactions}. */
public interface ProfileRepository {

    /** The stored profile, or an empty one in a new vault. */
    CandidateProfile load();

    /** Replaces the stored profile. */
    void save(CandidateProfile profile);
}
