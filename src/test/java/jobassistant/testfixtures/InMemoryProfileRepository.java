package jobassistant.testfixtures;

import jobassistant.app.port.ProfileRepository;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.ContactDetails;

/** The profile kept in memory. */
public final class InMemoryProfileRepository implements ProfileRepository {

    private volatile CandidateProfile profile = CandidateProfile.empty();
    private volatile ContactDetails contact = ContactDetails.none();

    @Override
    public CandidateProfile load() {
        return profile;
    }

    @Override
    public void save(CandidateProfile newProfile) {
        profile = newProfile;
    }

    @Override
    public ContactDetails loadContact() {
        return contact;
    }

    @Override
    public void saveContact(ContactDetails newContact) {
        contact = newContact;
    }
}
