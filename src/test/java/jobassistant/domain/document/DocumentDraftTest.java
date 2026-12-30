package jobassistant.domain.document;

import static jobassistant.testfixtures.DocumentBuilder.aLetter;
import static jobassistant.testfixtures.DocumentBuilder.aResume;
import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import jobassistant.domain.document.DocumentOutline.Line;
import jobassistant.domain.document.DocumentOutline.LineKind;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.ContactDetails;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SRS-40")
@Tag("SRS-41")
@DisplayName("A document being edited")
class DocumentDraftTest {

    private final EvidenceItem api = anEvidence().project("Built a REST API").build();
    private final EvidenceItem java = anEvidence().skill("Java").build();
    private final ClaimFacts facts = ClaimFacts.of(List.of(api, java), CandidateProfile.empty(), Set.of("Java"),
            YearMonth.of(2026, 12));
    private final DocumentBody body = aResume().claim(Section.PROJECTS, "Built a REST API", api)
            .claim(Section.SKILLS, "Java", java).build();
    private final Claim claim = body.claims().getFirst().claim();

    @Test
    @DisplayName("a change keeps the claim's place and section, and only that claim is checked again")
    void change() {
        DocumentDraft before = DocumentDraft.open(body, facts);

        DocumentDraft after = before.change(claim.withText("Led a team of 12 engineers"), facts);

        assertThat(after.body().claims()).extracting(SectionClaim::section)
                .containsExactly(Section.PROJECTS, Section.SKILLS);
        assertThat(after.review().isExportable()).isFalse();
        assertThat(after.review().checks().get(1)).isSameAs(before.review().checks().get(1));
        assertThat(before.body()).isEqualTo(body);
    }

    @Test
    @Tag("SRS-39")
    @DisplayName("a claim that needs other evidence is supported by linking it, or the document by removing it")
    void supportOrRemove() {
        DocumentDraft flagged = DocumentDraft.open(body, facts)
                .change(claim.withText("Built a REST API in Java"), facts);
        assertThat(flagged.review().isExportable()).isFalse();
        Claim changed = flagged.review().claims().getFirst();

        assertThat(flagged.change(changed.withLink(java.id(), true), facts).review().isExportable()).isTrue();
        DocumentDraft removed = flagged.remove(claim.id());
        assertThat(removed.review().isExportable()).isTrue();
        assertThat(removed.body().claims()).hasSize(1);
        assertThat(changed.withLink(java.id(), true).withLink(java.id(), false)).isEqualTo(changed);
    }

    @Test
    @Tag("SRS-42")
    @DisplayName("contact details stand at the top, and a letter ends with the name")
    void outline() {
        ContactDetails contact = new ContactDetails("Juan Dela Cruz", "juan@example.com", "", "Manila");
        assertThat(DocumentOutline.of(body, contact)).extracting(Line::kind, Line::text).startsWith(
                org.assertj.core.api.Assertions.tuple(LineKind.NAME, "Juan Dela Cruz"),
                org.assertj.core.api.Assertions.tuple(LineKind.CONTACT, "juan@example.com | Manila"));
        DocumentBody letter = aLetter().claim(Section.LETTER, "I use Java.", java).build();
        assertThat(DocumentOutline.of(letter, contact)).extracting(Line::text)
                .endsWith("I use Java.", "Thank you.", "Sincerely,", "Juan Dela Cruz");
        assertThat(DocumentOutline.of(letter, ContactDetails.none())).extracting(Line::text)
                .startsWith("Dear Hiring Manager,").endsWith("Thank you.");
        assertThat(contact.toString()).doesNotContain("Juan", "juan", "Manila");
    }
}
