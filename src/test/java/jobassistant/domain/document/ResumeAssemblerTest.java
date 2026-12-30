package jobassistant.domain.document;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import jobassistant.domain.document.DocumentOutline.Line;
import jobassistant.domain.document.DocumentOutline.LineKind;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SRS-34")
@Tag("SRS-37")
@DisplayName("Resume assembly")
class ResumeAssemblerTest {

    private static final YearMonth TODAY = YearMonth.of(2026, 12);
    private static final Employment ACME =
            Employment.between("Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3));

    private static DocumentBody resume(CandidateProfile profile, Map<EvidenceItem, String> wording,
            EvidenceItem... evidence) {
        EvidenceSelection selection = EvidenceSelection.forJob(List.of(), List.of(), List.of(evidence), profile);
        return ResumeAssembler.assemble(profile, selection, wording.entrySet().stream().collect(
                Collectors.toMap(entry -> entry.getKey().id(), Map.Entry::getValue)), TODAY);
    }

    private static List<String> text(DocumentBody body) {
        return DocumentOutline.of(body, ContactDetails.none()).stream().map(Line::text).toList();
    }

    @Test
    @DisplayName("employer, title and dates are shown exactly as in the profile")
    void structuredFieldsAreCopiedVerbatim() {
        DocumentBody body = resume(aProfile().employment(ACME).build(), Map.of());

        assertThat(body.fields()).containsExactly(ACME);
        assertThat(text(body)).containsExactly("Experience", "Acme Corp", "Junior Developer", "Jun 2025 – Mar 2026");
    }

    @Test
    @DisplayName("sections stand in a fixed order, the newest entry first, and an empty one is left out")
    void sections() {
        CandidateProfile profile = aProfile().employment(ACME)
                .employment(Employment.ongoing("Example Co", "Developer", YearMonth.of(2026, 4)))
                .education(Education.ongoing("Example University", "BS Computer Science", YearMonth.of(2023, 8)))
                .certification(Certification.expiring("Example Certified Developer", "Example Institute",
                        YearMonth.of(2025, 1), YearMonth.of(2028, 1))).build();

        assertThat(text(resume(profile, Map.of(), anEvidence().skill("Java").build(), anEvidence().skill("SQL").build(),
                anEvidence().experience("Fixed 40 reported bugs").build()))).containsExactly(
                "Experience", "Example Co", "Developer", "Apr 2026 – Present",
                "Acme Corp", "Junior Developer", "Jun 2025 – Mar 2026", "Fixed 40 reported bugs",
                "Skills", "Java", "SQL",
                "Education", "Example University", "BS Computer Science", "Aug 2023 – Present",
                "Certifications", "Example Certified Developer", "Example Institute",
                "Issued Jan 2025, expires Jan 2028");
    }

    @Test
    @Tag("SRS-38")
    @DisplayName("an expired certification is not shown")
    void expiredCertification() {
        CandidateProfile profile = aProfile().certification(Certification.expiring("Example Certified Developer",
                "Example Institute", YearMonth.of(2022, 1), YearMonth.of(2025, 1))).build();

        assertThat(resume(profile, Map.of()).fields()).isEmpty();
    }

    @Test
    @Tag("SRS-36")
    @DisplayName("a claim links to its item, in the model's words where there are any")
    void claims() {
        EvidenceItem api = anEvidence().project("REST API for inventory\n  with Spring Boot").build();
        EvidenceItem app = anEvidence().project("Attendance app").build();

        DocumentBody body = resume(CandidateProfile.empty(), Map.of(app, "Built an attendance app"), api, app);

        assertThat(body.claims()).extracting(SectionClaim::section).containsOnly(Section.PROJECTS);
        assertThat(body.claims()).extracting(placed -> placed.claim().text())
                .containsExactly("REST API for inventory with Spring Boot", "Built an attendance app");
        assertThat(body.claims()).extracting(placed -> placed.claim().evidence())
                .containsExactly(Set.of(api.id()), Set.of(app.id()));
        assertThat(DocumentOutline.of(body, ContactDetails.none())).filteredOn(line -> line.kind() == LineKind.CLAIM)
                .extracting(line -> line.claim().orElseThrow())
                .containsExactlyElementsOf(body.claims().stream().map(placed -> placed.claim().id()).toList());
    }

    @Test
    @DisplayName("a skill keeps its own words, and very long evidence is cut at a word")
    void ownWords() {
        EvidenceItem java = anEvidence().skill("Java").build();
        EvidenceItem longItem = anEvidence().project("word ".repeat(700)).build();

        DocumentBody body = resume(CandidateProfile.empty(), Map.of(java, "Expert Java"), java, longItem);

        assertThat(body.claims()).extracting(placed -> placed.claim().text()).contains("Java")
                .allSatisfy(text -> assertThat(text).hasSizeLessThanOrEqualTo(Claim.MAX_LENGTH).matches("Java|.*word"));
    }

    @Test
    @DisplayName("an item that names a structured value is recognized")
    void namesField() {
        CandidateProfile profile = aProfile().employment(ACME).build();

        assertThat(ResumeAssembler.namesField(anEvidence().experience("Built reports at Acme Corp").build(), profile))
                .isTrue();
        assertThat(ResumeAssembler.namesField(anEvidence().experience("Worked as junior developer").build(), profile))
                .isTrue();
        assertThat(ResumeAssembler.namesField(anEvidence().experience("Built reports").build(), profile)).isFalse();
    }
}
