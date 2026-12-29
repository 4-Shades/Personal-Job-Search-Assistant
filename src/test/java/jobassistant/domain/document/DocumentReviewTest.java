package jobassistant.domain.document;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Employment;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 8: flagged claims block export, and only changed claims are checked again. */
@Tag("unit")
@Tag("SRS-39")
@Tag("SRS-92")
@DisplayName("Document review")
class DocumentReviewTest {

    private static final Employment ACME =
            Employment.between("Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3));

    private final EvidenceItem java = anEvidence().skill("Java").build();
    private final EvidenceItem docker = anEvidence().inferred().skill("Docker").build();
    private final Claim supported = claim("Java", java);
    private final Claim unconfirmed = claim("Docker", docker);
    private final List<Claim> checked = new ArrayList<>();

    private static Claim claim(String text, EvidenceItem linked) {
        return new Claim(ClaimId.random(), text, Set.of(linked.id()));
    }

    private static ClaimFacts facts(EvidenceItem... evidence) {
        return facts(CandidateProfile.empty(), evidence);
    }

    private static ClaimFacts facts(CandidateProfile profile, EvidenceItem... evidence) {
        return ClaimFacts.of(List.of(evidence), profile, Set.of(), YearMonth.of(2027, 1));
    }

    private DocumentReview counted(List<Claim> claims, ClaimFacts facts) {
        ClaimValidator validator = new ClaimValidator();
        return DocumentReview.start(List.of(), claims, facts, (claim, known) -> {
            checked.add(claim);
            return validator.check(claim, known);
        });
    }

    @Test
    @DisplayName("Scenario: an untraceable claim blocks export, and the refusal names it")
    void flaggedBlocksExport() {
        ClaimFacts facts = facts(java, docker);
        DocumentReview review = DocumentReview.start(List.of(), List.of(supported, unconfirmed), facts);

        assertThat(review.isExportable()).isFalse();
        assertThat(review.flagged()).extracting(ClaimCheck::claim).containsExactly(unconfirmed);
        assertThatThrownBy(() -> review.requireExportable(facts)).isInstanceOf(UnsupportedClaimsException.class)
                .hasMessageContaining("Docker").hasMessageNotContaining("Java");
    }

    @Test
    @DisplayName("Scenario: removing the unsupported claim allows export")
    void removing() {
        ClaimFacts facts = facts(java, docker);
        DocumentReview review = DocumentReview.start(List.of(), List.of(supported, unconfirmed), facts)
                .remove(unconfirmed.id());

        assertThat(review.isExportable()).isTrue();
        assertThatCode(() -> review.requireExportable(facts)).doesNotThrowAnyException();
    }

    @Test
    @Tag("SRS-10")
    @DisplayName("Scenario: confirming the evidence clears the flag")
    void confirming() {
        DocumentReview review = DocumentReview.start(List.of(), List.of(unconfirmed), facts(docker));

        assertThat(review.recheck(facts(docker.confirm(UserEditFixture.token()))).isExportable()).isTrue();
    }

    @Test
    @Tag("SRS-41")
    @DisplayName("Scenario: after an edit, only the changed claim of 10 is checked again")
    void onlyChanged() {
        List<Claim> ten = IntStream.range(0, 10).mapToObj(i -> claim("Java", java)).toList();
        DocumentReview review = counted(ten, facts(java));
        checked.clear();

        DocumentReview edited = review.edit(ten.get(3).withText("Led a team of 12 engineers"), facts(java));

        assertThat(checked).extracting(Claim::id).containsExactly(ten.get(3).id());
        assertThat(edited.flagged()).hasSize(1);
        assertThat(edited.claims()).extracting(Claim::id).isEqualTo(ten.stream().map(Claim::id).toList());
        assertThat(review.isExportable()).as("the review before the edit is unchanged").isTrue();
    }

    @Test
    @Tag("SRS-41")
    @DisplayName("a claim is also checked again when its own evidence changed, and others are not")
    void changedEvidence() {
        EvidenceItem sql = anEvidence().skill("SQL").build();
        Claim aboutSql = claim("SQL", sql);
        DocumentReview review = counted(List.of(supported, aboutSql), facts(java, sql));
        checked.clear();

        DocumentReview after = review.recheck(facts(java, sql.withText("NoSQL stores", UserEditFixture.token())));

        assertThat(checked).containsExactly(aboutSql);
        assertThat(after.flagged()).extracting(ClaimCheck::claim).containsExactly(aboutSql);
    }

    @Test
    @DisplayName("export looks at the evidence as it is now: evidence deleted since the review blocks it")
    void staleReview() {
        DocumentReview review = DocumentReview.start(List.of(), List.of(supported), facts(java));
        assertThat(review.isExportable()).isTrue();

        assertThatThrownBy(() -> review.requireExportable(facts())).isInstanceOf(UnsupportedClaimsException.class);
    }

    @Test
    @Tag("SRS-37")
    @DisplayName("structured fields are not claims: they are the profile's own, and an altered one is refused")
    void structuredFields() {
        CandidateProfile profile = aProfile().employment(ACME).build();
        DocumentReview review = DocumentReview.start(List.of(ACME), List.of(supported), facts(profile, java));

        assertThat(review.fields()).containsExactly(ACME);
        assertThat(review.claims()).containsExactly(supported);

        Employment inflated =
                Employment.between("Acme Corp", "Senior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3));
        assertThatIllegalArgumentException().isThrownBy(
                () -> DocumentReview.start(List.of(inflated), List.of(), facts(profile, java)));
        assertThatThrownBy(() -> review.requireExportable(facts(java)))
                .as("the field was removed from the profile").isInstanceOf(UnsupportedClaimsException.class)
                .hasMessageContaining("no longer in your profile");
    }

    @Test
    @DisplayName("editing a claim the document does not have is refused, and so are two claims with one id")
    void unknownClaim() {
        DocumentReview review = DocumentReview.start(List.of(), List.of(supported), facts(java));

        assertThatIllegalArgumentException().isThrownBy(() -> review.edit(unconfirmed, facts(java)));
        assertThatIllegalArgumentException().isThrownBy(
                () -> DocumentReview.start(List.of(), List.of(supported, supported.withText("SQL")), facts(java)));
    }
}
