package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.List;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.StructuredField;

/** {@code aProfile().employment(acme).build()}: an empty profile unless fields are added. */
public final class ProfileBuilder {

    private final List<StructuredField> fields = new ArrayList<>();

    private ProfileBuilder() {
    }

    public static ProfileBuilder aProfile() {
        return new ProfileBuilder();
    }

    public ProfileBuilder employment(StructuredField employment) {
        return with(employment);
    }

    public ProfileBuilder education(StructuredField education) {
        return with(education);
    }

    public ProfileBuilder certification(StructuredField certification) {
        return with(certification);
    }

    public ProfileBuilder with(StructuredField field) {
        fields.add(field);
        return this;
    }

    public CandidateProfile build() {
        CandidateProfile profile = CandidateProfile.empty();
        for (StructuredField field : fields) {
            profile = profile.add(field, UserEditFixture.token());
        }
        return profile;
    }
}
