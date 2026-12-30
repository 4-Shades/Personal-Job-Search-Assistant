package jobassistant.domain.document;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.EvidenceMatch;
import jobassistant.domain.match.MatchStrength;
import jobassistant.domain.match.ProjectFit;
import jobassistant.domain.match.RequirementMatch;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Employment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SRS-34")
@DisplayName("Evidence selection for a job")
class EvidenceSelectionTest {

    private static final CandidateProfile NO_PROFILE = CandidateProfile.empty();

    private static RequirementMatch match(boolean required, MatchStrength strength, EvidenceItem... items) {
        JobRequirement requirement = required ? JobRequirement.required(RequirementCategory.TECHNOLOGY, "X")
                : JobRequirement.preferred(RequirementCategory.TECHNOLOGY, "X");
        return new RequirementMatch(requirement,
                Arrays.stream(items).map(item -> new EvidenceMatch(item, strength, 0.8)).toList(), List.of());
    }

    @Test
    @DisplayName("the item that supports the most of what the job requires comes first")
    void order() {
        EvidenceItem none = anEvidence().project("Nothing asked for").build();
        EvidenceItem partial = anEvidence().project("Partly").build();
        EvidenceItem preferred = anEvidence().project("Preferred only").build();
        EvidenceItem strong = anEvidence().project("Strong, twice").build();

        EvidenceSelection selection = EvidenceSelection.forJob(List.of(
                match(true, MatchStrength.STRONG, strong), match(true, MatchStrength.STRONG, strong),
                match(true, MatchStrength.PARTIAL, partial), match(false, MatchStrength.PARTIAL, preferred)),
                List.of(new ProjectFit(preferred, 0.7)), List.of(none, preferred, partial, strong), NO_PROFILE);

        assertThat(selection.projects()).containsExactly(strong, partial, preferred, none);
    }

    @Test
    @DisplayName("the project closer to the role comes first when nothing else decides")
    void projectFit() {
        EvidenceItem far = anEvidence().project("Far").build();
        EvidenceItem near = anEvidence().project("Near").build();

        assertThat(EvidenceSelection.forJob(List.of(), List.of(new ProjectFit(far, 0.5), new ProjectFit(near, 0.8)),
                List.of(far, near), NO_PROFILE).projects()).containsExactly(near, far);
    }

    @Test
    @Tag("SRS-10")
    @DisplayName("Inferred items, repeated texts, education and certifications are not selected")
    void leftOut() {
        EvidenceItem java = anEvidence().skill("Java").build();

        EvidenceSelection selection = EvidenceSelection.forJob(List.of(), List.of(), List.of(java,
                anEvidence().skill("java").build(), anEvidence().inferred().skill("Rust").build(),
                anEvidence().education("BS Example").build(), anEvidence().certification("Example Certified").build()),
                NO_PROFILE);

        assertThat(selection.skills()).containsExactly(java);
        assertThat(selection.forLetter()).containsExactly(java);
        assertThat(selection.bullets()).isEmpty();
        assertThat(selection.isEmpty()).isFalse();
        assertThat(EvidenceSelection.forJob(List.of(), List.of(), List.of(), NO_PROFILE).isEmpty()).isTrue();
    }

    @Test
    @DisplayName("each section has a limit, so a resume stays short")
    void limits() {
        List<EvidenceItem> many = Stream.of("a", "b", "c").flatMap(kind -> IntStream.range(0, 40).mapToObj(i ->
                switch (kind) {
                    case "a" -> anEvidence().experience("Work " + i).build();
                    case "b" -> anEvidence().project("Project " + i).build();
                    default -> anEvidence().skill("Skill " + i).build();
                })).toList();

        EvidenceSelection selection = EvidenceSelection.forJob(List.of(), List.of(), many, NO_PROFILE);

        assertThat(selection.experience()).hasSize(EvidenceSelection.MAX_EXPERIENCE);
        assertThat(selection.projects()).hasSize(EvidenceSelection.MAX_PROJECTS);
        assertThat(selection.skills()).hasSize(EvidenceSelection.MAX_SKILLS);
    }

    @Test
    @Tag("SRS-35")
    @DisplayName("a letter uses what supports a requirement, work before skills, and is filled up to three items")
    void letter() {
        EvidenceItem skill = anEvidence().skill("Java").build();
        EvidenceItem work = anEvidence().experience("Wrote services in Java").build();
        EvidenceItem other = anEvidence().experience("Answered phones").build();
        EvidenceItem another = anEvidence().experience("Sorted mail").build();

        EvidenceSelection selection = EvidenceSelection.forJob(
                List.of(match(true, MatchStrength.STRONG, skill, work)), List.of(),
                List.of(other, another, skill, work), NO_PROFILE);

        assertThat(selection.forLetter()).containsExactly(work, skill, other);
    }

    @Test
    @Tag("SRS-37")
    @DisplayName("items that name an employer take no place in the letter from items that do not")
    void letterWithoutEmployers() {
        CandidateProfile profile = aProfile().employment(Employment.ongoing("Acme Corp", "Developer",
                YearMonth.of(2025, 6))).build();
        List<EvidenceItem> atAcme = IntStream.range(0, 6).mapToObj(i ->
                anEvidence().experience("Built report " + i + " at Acme Corp").build()).toList();
        EvidenceItem free = anEvidence().experience("Fixed 40 bugs").build();

        EvidenceSelection selection = EvidenceSelection.forJob(List.of(), List.of(),
                Stream.concat(atAcme.stream(), Stream.of(free)).toList(), profile);

        assertThat(selection.forLetter()).containsExactly(free);
        assertThat(selection.experience()).hasSize(7);
    }
}
