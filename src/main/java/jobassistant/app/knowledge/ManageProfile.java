package jobassistant.app.knowledge;

import java.util.Objects;
import java.util.function.UnaryOperator;
import jobassistant.app.port.ProfileRepository;
import jobassistant.app.port.TargetsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.UserEdit;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.JobTargets;
import jobassistant.domain.profile.ProfileSuggestion;
import jobassistant.domain.profile.StructuredField;

/**
 * The profile form: the structured fields only the user changes (SRS-12) and the job targets
 * (SRS-30). Each change loads, changes and saves the profile in one transaction.
 */
public final class ManageProfile {

    private final Transactions transactions;
    private final ProfileRepository profiles;
    private final TargetsRepository targets;

    public ManageProfile(Transactions transactions, ProfileRepository profiles, TargetsRepository targets) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.targets = Objects.requireNonNull(targets, "targets");
    }

    public CandidateProfile profile() {
        return transactions.inTransaction(profiles::load);
    }

    public CandidateProfile add(StructuredField field, UserEdit edit) {
        return change(profile -> profile.add(field, edit));
    }

    public CandidateProfile replace(StructuredField current, StructuredField replacement, UserEdit edit) {
        return change(profile -> profile.replace(current, replacement, edit));
    }

    public CandidateProfile remove(StructuredField field, UserEdit edit) {
        return change(profile -> profile.remove(field, edit));
    }

    /** The user accepts a field an import suggested (SRS-12). */
    public CandidateProfile accept(ProfileSuggestion suggestion, UserEdit edit) {
        return change(profile -> profile.accept(suggestion, edit));
    }

    public ContactDetails contact() {
        return transactions.inTransaction(profiles::loadContact);
    }

    public void saveContact(ContactDetails contact, UserEdit edit) {
        Objects.requireNonNull(contact, "contact");
        Objects.requireNonNull(edit, "edit");
        transactions.run(() -> profiles.saveContact(contact));
    }

    public JobTargets targets() {
        return transactions.inTransaction(targets::load);
    }

    public void saveTargets(JobTargets newTargets) {
        Objects.requireNonNull(newTargets, "newTargets");
        transactions.run(() -> targets.save(newTargets));
    }

    private CandidateProfile change(UnaryOperator<CandidateProfile> change) {
        return transactions.inTransaction(() -> {
            CandidateProfile changed = change.apply(profiles.load());
            profiles.save(changed);
            return changed;
        });
    }
}
