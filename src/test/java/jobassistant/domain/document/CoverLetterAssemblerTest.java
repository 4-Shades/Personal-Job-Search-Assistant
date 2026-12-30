package jobassistant.domain.document;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import jobassistant.domain.document.DocumentOutline.Line;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.EvidenceMatch;
import jobassistant.domain.match.MatchStrength;
import jobassistant.domain.match.RequirementMatch;
import jobassistant.domain.profile.ContactDetails;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SRS-35")
@DisplayName("Cover letter assembly")
class CoverLetterAssemblerTest {

    private final EvidenceItem java = anEvidence().skill("Java").build();
    private final Claim claim = new Claim(ClaimId.random(), "I wrote services in Java.", Set.of(java.id()));

    private RequirementMatch match(RequirementCategory category, String text, MatchStrength strength) {
        return new RequirementMatch(JobRequirement.required(category, text), strength == MatchStrength.MISSING ? List.of()
                : List.of(new EvidenceMatch(java, strength, 0.8)), List.of());
    }

    @Test
    @DisplayName("it names the role, the company and what the posting asks for, around the claims")
    void letter() {
        DocumentBody body = CoverLetterAssembler.assemble(
                aJob().title("Backend Developer").company("Acme Corp").build(), List.of(
                        match(RequirementCategory.TECHNOLOGY, "Java", MatchStrength.STRONG),
                        match(RequirementCategory.TECHNOLOGY, "Rust", MatchStrength.MISSING),
                        match(RequirementCategory.SKILL, "API design", MatchStrength.PARTIAL),
                        match(RequirementCategory.SKILL, "unit testing", MatchStrength.STRONG)), List.of(claim));

        assertThat(DocumentOutline.of(body, ContactDetails.none()).stream().map(Line::text)).containsExactly("Dear Hiring Manager,",
                "I am applying for the position of Backend Developer at Acme Corp. Your posting asks for Java and"
                        + " unit testing. This is the part of my background closest to it.",
                "I wrote services in Java.", CoverLetterAssembler.CLOSING);
        assertThat(body.fields()).isEmpty();
    }

    @Test
    @Tag("SRS-22")
    @DisplayName("a title or company that is not stated is not made up")
    void notStated() {
        var job = aJob().title(null).company(null).build();

        assertThat(CoverLetterAssembler.assemble(job, List.of(), List.of(claim)).opening())
                .isEqualTo("Dear Hiring Manager,\nI am applying for the position you advertised.");
    }

    @Test
    @DisplayName("a letter has no resume sections and a resume no letter section")
    void sectionsBelongToTheKind() {
        assertThatThrownBy(() -> new DocumentBody(DocumentKind.COVER_LETTER, "", List.of(),
                List.of(new SectionClaim(Section.SKILLS, claim)), "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DocumentBody(DocumentKind.RESUME, "", List.of(),
                List.of(new SectionClaim(Section.LETTER, claim)), "")).isInstanceOf(IllegalArgumentException.class);
    }
}
