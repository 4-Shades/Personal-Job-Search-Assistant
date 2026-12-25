package jobassistant.testfixtures;

import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceType;

/**
 * {@code anEvidence().verified().skill("Docker").build()} (TDD.md section 4).
 *
 * <p>Defaults: a Verified skill "Java". A Verified item is entered by the user unless a
 * document is given, in which case it is derived and then confirmed, the way the app does it.
 * An Inferred item defaults to the source "resume.pdf".
 */
public final class EvidenceBuilder {

    private EvidenceType type = EvidenceType.SKILL;
    private String text = "Java";
    private boolean verified = true;
    private EvidenceSource source;

    private EvidenceBuilder() {
    }

    public static EvidenceBuilder anEvidence() {
        return new EvidenceBuilder();
    }

    public EvidenceBuilder verified() {
        verified = true;
        return this;
    }

    public EvidenceBuilder inferred() {
        verified = false;
        return this;
    }

    public EvidenceBuilder of(EvidenceType type, String text) {
        this.type = type;
        this.text = text;
        return this;
    }

    public EvidenceBuilder skill(String text) {
        return of(EvidenceType.SKILL, text);
    }

    public EvidenceBuilder project(String text) {
        return of(EvidenceType.PROJECT, text);
    }

    public EvidenceBuilder experience(String text) {
        return of(EvidenceType.EXPERIENCE, text);
    }

    public EvidenceBuilder education(String text) {
        return of(EvidenceType.EDUCATION, text);
    }

    public EvidenceBuilder certification(String text) {
        return of(EvidenceType.CERTIFICATION, text);
    }

    public EvidenceBuilder fromDocument(String fileName) {
        source = EvidenceSource.document(fileName);
        return this;
    }

    public EvidenceBuilder fromRepository(String name) {
        source = EvidenceSource.repository(name);
        return this;
    }

    public EvidenceItem build() {
        if (verified && source == null) {
            return EvidenceItem.enteredByUser(type, text, UserEditFixture.token());
        }
        EvidenceItem derived = EvidenceItem.derived(
                type, text, source == null ? EvidenceSource.document("resume.pdf") : source);
        return verified ? derived.confirm(UserEditFixture.token()) : derived;
    }
}
