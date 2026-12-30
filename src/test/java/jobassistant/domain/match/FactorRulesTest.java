package jobassistant.domain.match;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.JobTargets;
import jobassistant.testfixtures.JobBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** What each factor means (SRS 2.2.4), test list 6.1. */
@Tag("unit")
@Tag("SRS-26")
@DisplayName("Factor values")
class FactorRulesTest {

    private static final YearMonth TODAY = YearMonth.of(2027, 1);

    private static JobRequirement required(RequirementCategory category, String text) {
        return JobRequirement.required(category, text);
    }

    private static RequirementMatch match(JobRequirement requirement, MatchStrength strength) {
        return new RequirementMatch(requirement, strength == MatchStrength.MISSING ? List.of()
                : List.of(new EvidenceMatch(anEvidence().skill("x").build(), strength, 0.9)), List.of());
    }

    private static FactorBreakdown breakdown(JobBuilder job, List<RequirementMatch> matches) {
        return FactorRules.evaluate(withRequirements(job, matches), matches, List.of(), CandidateProfile.empty(),
                JobTargets.none(), TODAY);
    }

    private static Job withRequirements(JobBuilder job, List<RequirementMatch> matches) {
        return job.requirements(matches.stream().map(RequirementMatch::requirement).toList()).build();
    }

    private static double value(FactorBreakdown breakdown, Factor factor) {
        return breakdown.values().value(factor).orElseThrow();
    }

    @Nested
    @DisplayName("Skills and technology")
    class Coverage {

        @Test
        @DisplayName("S is the covered share of skills: Strong counts fully, Partial half, preferred items half as much")
        void skills() {
            FactorBreakdown found = breakdown(aJob(), List.of(
                    match(required(RequirementCategory.SKILL, "REST API design"), MatchStrength.STRONG),
                    match(required(RequirementCategory.SKILL, "Unit testing"), MatchStrength.PARTIAL),
                    match(JobRequirement.preferred(RequirementCategory.SKILL, "Mentoring"), MatchStrength.MISSING)));

            assertThat(value(found, Factor.SKILLS)).isCloseTo(1.5 / 2.5, within(1e-9));
            assertThat(found.reasons(Factor.SKILLS)).containsExactly("1 strong, 1 partial, 1 missing");
            assertThat(found.values().isStated(Factor.TECHNOLOGY)).isFalse();
        }

        @Test
        @DisplayName("a requirement listed as both skill and technology is counted once, in T")
        void neverInBoth() {
            FactorBreakdown found = breakdown(aJob(), List.of(
                    match(required(RequirementCategory.SKILL, "docker"), MatchStrength.STRONG),
                    match(required(RequirementCategory.SKILL, "Teamwork"), MatchStrength.MISSING),
                    match(JobRequirement.preferred(RequirementCategory.TECHNOLOGY, "Docker"), MatchStrength.STRONG),
                    match(required(RequirementCategory.TECHNOLOGY, "Java"), MatchStrength.MISSING)));

            assertThat(value(found, Factor.SKILLS)).isZero();
            assertThat(value(found, Factor.TECHNOLOGY)).as("Docker is required, as the skill says").isEqualTo(0.5);
        }

        @Test
        @Tag("SRS-28")
        @DisplayName("a job that lists none excludes the factor")
        void notStated() {
            FactorBreakdown found = breakdown(aJob(), List.of());

            assertThat(found.values().isStated(Factor.SKILLS)).isFalse();
            assertThat(found.reasons(Factor.SKILLS)).containsExactly("Excluded: not stated in job");
            assertThat(found.reasons(Factor.EXPERIENCE)).containsExactly("Excluded: not stated in job");
        }
    }

    @Nested
    @Tag("SRS-32")
    @DisplayName("A missing requirement that was read several times")
    class MissingOnce {

        private static final JobRequirement SKILL = required(RequirementCategory.SKILL, "AWS Certified Developer");
        private static final JobRequirement AWS = required(RequirementCategory.TECHNOLOGY, "AWS");
        private static final JobRequirement CERTIFICATION =
                required(RequirementCategory.QUALIFICATION, "AWS Certified Developer");

        private FactorBreakdown found(String description, MatchStrength aws) {
            return breakdown(aJob().description(description), List.of(match(SKILL, MatchStrength.MISSING),
                    match(AWS, aws), match(required(RequirementCategory.TECHNOLOGY, "Java"), MatchStrength.STRONG),
                    match(CERTIFICATION, MatchStrength.MISSING)));
        }

        @Test
        @DisplayName("one missing certification lowers the score once, in E, and T says why AWS is not counted")
        void once() {
            FactorBreakdown found = found("- Java\n- AWS  Certified Developer", MatchStrength.MISSING);

            assertThat(value(found, Factor.EXPERIENCE)).isZero();
            assertThat(value(found, Factor.TECHNOLOGY)).isEqualTo(1.0);
            assertThat(found.reasons(Factor.TECHNOLOGY)).containsExactly("1 strong, 0 partial, 0 missing",
                    "Not counted again: AWS, missing with AWS Certified Developer");
            assertThat(found.values().isStated(Factor.SKILLS)).isFalse();
            assertThat(found.reasons(Factor.SKILLS))
                    .containsExactly("Excluded: what it asks for is counted in another factor");
        }

        @Test
        @DisplayName("AWS counts on its own when the job also asks for it apart from the certification")
        void askedApart() {
            FactorBreakdown found = found("- AWS Certified Developer\n- 2 years with AWS", MatchStrength.MISSING);

            assertThat(value(found, Factor.TECHNOLOGY)).isEqualTo(0.5);
        }

        @Test
        @DisplayName("what the candidate does have is counted as before")
        void presentCounts() {
            assertThat(value(found("AWS Certified Developer", MatchStrength.PARTIAL), Factor.TECHNOLOGY))
                    .isEqualTo(0.75);
        }

        @Test
        @DisplayName("a chain of readings counts once, and as required if one of them is")
        void chain() {
            FactorBreakdown found = breakdown(aJob().description("Must know REST API design. Teamwork."), List.of(
                    match(required(RequirementCategory.SKILL, "REST"), MatchStrength.MISSING),
                    match(required(RequirementCategory.SKILL, "REST API"), MatchStrength.MISSING),
                    match(JobRequirement.preferred(RequirementCategory.SKILL, "REST API design"), MatchStrength.MISSING),
                    match(required(RequirementCategory.SKILL, "Teamwork"), MatchStrength.STRONG)));

            assertThat(value(found, Factor.SKILLS)).isEqualTo(0.5);
        }
    }

    @Nested
    @DisplayName("Experience, education and certification")
    class Experience {

        private FactorBreakdown years(int minimum, Employment... jobs) {
            var profile = aProfile();
            for (Employment job : jobs) {
                profile.employment(job);
            }
            return FactorRules.evaluate(aJob().minimumYears(minimum).build(), List.of(), List.of(), profile.build(),
                    JobTargets.none(), TODAY);
        }

        private static Employment between(String from, String to) {
            return Employment.between("Acme", "Developer", YearMonth.parse(from), YearMonth.parse(to));
        }

        @Test
        @DisplayName("the stated years are compared with the employment in the profile")
        void yearsShare() {
            FactorBreakdown found = years(3, between("2024-01", "2025-06"));

            assertThat(value(found, Factor.EXPERIENCE)).isCloseTo(0.5, within(1e-9));
            assertThat(found.reasons(Factor.EXPERIENCE)).containsExactly("1.5 of 3 years of employment");
        }

        @Test
        @DisplayName("overlapping jobs count once, an ongoing job counts until now, a future one not at all")
        void overlaps() {
            assertThat(value(years(4, between("2024-01", "2025-06"), between("2025-01", "2025-12"),
                    between("2028-01", "2029-12")), Factor.EXPERIENCE)).isCloseTo(0.5, within(1e-9));
            assertThat(value(years(2, Employment.ongoing("Acme", "Developer", YearMonth.of(2026, 1))),
                    Factor.EXPERIENCE)).isCloseTo(0.5, within(1e-9));
        }

        @Test
        @DisplayName("more years than asked count as 1, and just under is not rounded up to enough")
        void limits() {
            assertThat(value(years(1, between("2020-01", "2025-12")), Factor.EXPERIENCE)).isEqualTo(1.0);
            assertThat(value(years(0), Factor.EXPERIENCE)).isEqualTo(1.0);
            FactorBreakdown almost = years(3, between("2023-01", "2025-11"));
            assertThat(value(almost, Factor.EXPERIENCE)).isLessThan(1.0);
            assertThat(almost.reasons(Factor.EXPERIENCE)).containsExactly("2.9 of 3 years of employment");
        }

        @Test
        @DisplayName("years and qualifications count equally")
        void withQualifications() {
            List<RequirementMatch> matches = List.of(match(required(RequirementCategory.QUALIFICATION, "CCNA"),
                    MatchStrength.MISSING));

            FactorBreakdown found = breakdown(aJob().minimumYears(0), matches);

            assertThat(value(found, Factor.EXPERIENCE)).isEqualTo(0.5);
            assertThat(found.reasons(Factor.EXPERIENCE)).containsExactly("No minimum years of employment",
                    "Qualifications: 0 strong, 0 partial, 1 missing");
        }
    }

    @Nested
    @DisplayName("Projects")
    class Projects {

        private FactorBreakdown projects(double... similarities) {
            List<ProjectFit> fits = new ArrayList<>();
            for (double similarity : similarities) {
                fits.add(new ProjectFit(anEvidence().project("Project " + similarity).build(), similarity));
            }
            return FactorRules.evaluate(aJob().build(), List.of(), fits, CandidateProfile.empty(), JobTargets.none(),
                    TODAY);
        }

        @Test
        @DisplayName("P follows the best-matching project: 0 up to similarity 0.60, 1 from 0.75")
        void bestProject() {
            assertThat(value(projects(0.55, 0.60), Factor.PROJECTS)).isZero();
            assertThat(value(projects(0.40, 0.675), Factor.PROJECTS)).isCloseTo(0.5, within(1e-9));
            assertThat(value(projects(0.80), Factor.PROJECTS)).isEqualTo(1.0);
            assertThat(projects(0.40, 0.675).reasons(Factor.PROJECTS))
                    .containsExactly("Best-matching project: Project 0.675");
        }

        @Test
        @DisplayName("without a Verified project P is 0 and says so")
        void none() {
            assertThat(value(projects(), Factor.PROJECTS)).isZero();
            assertThat(projects().reasons(Factor.PROJECTS)).containsExactly("No Verified project in your evidence");
        }

        @Test
        @Tag("SRS-28")
        @DisplayName("a job without a title, skills or technologies names no role to compare with")
        void noRole() {
            FactorBreakdown found = FactorRules.evaluate(aJob().title(null).build(), List.of(), List.of(),
                    CandidateProfile.empty(), JobTargets.none(), TODAY);

            assertThat(found.values().isStated(Factor.PROJECTS)).isFalse();
        }

        @Test
        @DisplayName("Inferred projects are refused")
        void verifiedOnly() {
            var inferred = anEvidence().inferred().project("Unconfirmed").build();

            org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                    .isThrownBy(() -> new ProjectFit(inferred, 0.9));
        }
    }

    @Nested
    @Tag("SRS-30")
    @DisplayName("Career alignment")
    class Career {

        private static final JobTargets TARGETS = new JobTargets(List.of("Backend Developer"),
                List.of("Manila", "Remote"), Set.of());

        private FactorBreakdown career(JobBuilder job, JobTargets targets) {
            return FactorRules.evaluate(job.build(), List.of(), List.of(), CandidateProfile.empty(), targets, TODAY);
        }

        @Test
        @DisplayName("Scenario: career alignment uses my targets: Cebu lowers C and the explanation names it")
        void locationMismatch() {
            FactorBreakdown found = career(aJob().title("Backend Developer").location("Cebu")
                    .arrangement(WorkArrangement.ONSITE), TARGETS);

            assertThat(value(found, Factor.CAREER)).isEqualTo(0.5);
            assertThat(found.reasons(Factor.CAREER)).containsExactly(
                    "Role: Backend Developer matches your target Backend Developer",
                    "Location mismatch: Cebu is not one of your targets (Manila, Remote)");
        }

        @Test
        @DisplayName("a place inside a longer location matches, and a remote job matches the target Remote")
        void locations() {
            assertThat(value(career(aJob().title(null).location("Makati, Metro Manila"), TARGETS), Factor.CAREER))
                    .isEqualTo(1.0);
            assertThat(value(career(aJob().title(null).location("Cebu").arrangement(WorkArrangement.REMOTE), TARGETS),
                    Factor.CAREER)).isEqualTo(1.0);
        }

        @Test
        @DisplayName("a title with all the target's words matches; with some of them it counts half")
        void roles() {
            JobTargets role = new JobTargets(List.of("Backend Developer"), List.of(), Set.of());

            assertThat(value(career(aJob().title("Senior Back-End Developer (Java)"), role), Factor.CAREER))
                    .isEqualTo(1.0);
            assertThat(value(career(aJob().title("Frontend Developer"), role), Factor.CAREER)).isEqualTo(0.5);
            assertThat(value(career(aJob().title("Registered Nurse"), role), Factor.CAREER)).isZero();
        }

        @Test
        @DisplayName("the work arrangement counts when I target one and the job states one")
        void arrangement() {
            JobTargets remote = new JobTargets(List.of(), List.of(), Set.of(WorkArrangement.REMOTE));

            FactorBreakdown onsite = career(aJob().arrangement(WorkArrangement.ONSITE), remote);

            assertThat(value(onsite, Factor.CAREER)).isZero();
            assertThat(onsite.reasons(Factor.CAREER))
                    .containsExactly("Work arrangement mismatch: On-site is not one of your targets (Remote)");
        }

        @Test
        @Tag("SRS-28")
        @DisplayName("C is excluded when the job states nothing to compare, or when I set no targets")
        void excluded() {
            assertThat(career(aJob().title(null), TARGETS).reasons(Factor.CAREER))
                    .containsExactly("Excluded: not stated in job");
            assertThat(career(aJob(), JobTargets.none()).reasons(Factor.CAREER))
                    .containsExactly("Excluded: you have not set any targets in your profile");
        }
    }
}
