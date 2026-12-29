package jobassistant.domain.document;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import jobassistant.domain.document.ClaimProblem.Kind;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.testfixtures.ProfileBuilder;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** BDD.md section 8 and TDD.md test list 6.4: which claims are supported. */
@Tag("unit")
@Tag("SRS-38")
@Tag("SRS-92")
@DisplayName("Claim validator")
class ClaimValidatorTest {

    private static final YearMonth TODAY = YearMonth.of(2027, 1);
    private static final String API = "Built a REST API for inventory tracking with Spring Boot and PostgreSQL";

    private final ClaimValidator validator = new ClaimValidator();
    private final List<EvidenceItem> stored = new ArrayList<>();
    private ProfileBuilder profile = aProfile();
    private Set<String> watched = Set.of();

    private ClaimCheck check(String text, EvidenceItem... linked) {
        Arrays.stream(linked).filter(item -> !stored.contains(item)).forEach(stored::add);
        return check(new Claim(ClaimId.random(), text,
                Arrays.stream(linked).map(EvidenceItem::id).collect(Collectors.toSet())));
    }

    private ClaimCheck check(Claim claim) {
        return validator.check(claim, ClaimFacts.of(stored, profile.build(), watched, TODAY));
    }

    private static EvidenceItem project(String text) {
        return anEvidence().project(text).build();
    }

    private static List<Kind> kinds(ClaimCheck check) {
        return check.problems().stream().map(ClaimProblem::kind).toList();
    }

    @Nested
    @Tag("SRS-36")
    @Tag("SRS-39")
    @DisplayName("evidence links")
    class Links {

        @Test
        @DisplayName("a claim with no evidence links is flagged")
        void claimWithoutVerifiedEvidenceIsFlagged() {
            assertThat(kinds(check("Java"))).containsExactly(Kind.NO_EVIDENCE);
        }

        @Test
        @DisplayName("a claim linked only to Inferred evidence is flagged, until the user confirms the item")
        void inferred() {
            EvidenceItem java = anEvidence().inferred().skill("Java").build();
            Claim claim = new Claim(ClaimId.random(), "Java", Set.of(java.id()));
            stored.add(java);
            assertThat(kinds(check(claim))).containsExactly(Kind.UNCONFIRMED_EVIDENCE);

            stored.set(0, java.confirm(UserEditFixture.token()));

            assertThat(check(claim).isValid()).isTrue();
        }

        @Test
        @DisplayName("one unconfirmed link among Verified ones is flagged too")
        void mixed() {
            assertThat(kinds(check("Java and Docker", anEvidence().skill("Java").build(),
                    anEvidence().inferred().skill("Docker").build()))).containsExactly(Kind.UNCONFIRMED_EVIDENCE);
        }

        @Test
        @DisplayName("a claim linked to deleted evidence is flagged")
        void deleted() {
            assertThat(kinds(check(new Claim(ClaimId.random(), "Java", Set.of(EvidenceId.random())))))
                    .containsExactly(Kind.EVIDENCE_GONE);
        }
    }

    @Nested
    @DisplayName("supported claims")
    class Supported {

        @ParameterizedTest
        @ValueSource(strings = {
                API,
                "Developed a REST API that tracks inventory, using Spring Boot and PostgreSQL.",
                "Implemented inventory-tracking REST APIs in Spring Boot",
                "Designed and built a PostgreSQL-backed API for tracking inventories"})
        @DisplayName("the same facts in other words are valid")
        void rephrased(String text) {
            assertThat(check(text, project(API)).problems()).isEmpty();
        }

        @Test
        @DisplayName("numbers, dates and results in the evidence may be repeated, also as words")
        void numbers() {
            EvidenceItem item = project("Reduced report time by 40% for 1,200 users in a 3 month project, June 2025");

            assertThat(check("Reduced report time by 40 percent for 1200 users in three months (Jun 2025)", item)
                    .problems()).isEmpty();
        }
    }

    @Nested
    @DisplayName("years of experience")
    class Years {

        private void employed(String title, String from, String to) {
            profile.employment(Employment.between("Acme Corp", title, YearMonth.parse(from), YearMonth.parse(to)));
        }

        @ParameterizedTest
        @ValueSource(strings = {"3 years of Java experience", "Three years of Java", "3+ years of experience in Java",
                "2-3 years of Java experience", "Java developer with 3 yrs experience", "36 months of Java",
                "\uFF13 years of Java experience", "Over a decade of Java experience", "Several years of Java",
                "A year of Java experience"})
        @DisplayName("Scenario: an inflated claim is caught: 10 months are not 3 years")
        void inflated(String text) {
            employed("Junior Java Developer", "2025-06", "2026-03");

            assertThat(kinds(check(text, anEvidence().skill("Java").build()))).contains(Kind.YEARS);
        }

        @Test
        @DisplayName("the employment in the profile supports up to its months, and \"over\" needs more")
        void total() {
            employed("Developer", "2024-01", "2025-12");
            EvidenceItem java = anEvidence().skill("Java").build();

            assertThat(kinds(check("2 years of professional experience", java))).doesNotContain(Kind.YEARS);
            assertThat(kinds(check("24 months of work experience", java))).doesNotContain(Kind.YEARS);
            assertThat(kinds(check("Over 2 years of professional experience", java))).contains(Kind.YEARS);
            assertThat(kinds(check("3 years of professional experience", java))).contains(Kind.YEARS);
        }

        @Test
        @DisplayName("years in one field need employment with that title: JavaScript years are not Java years")
        void field() {
            employed("JavaScript Developer", "2022-01", "2025-12");
            EvidenceItem java = anEvidence().skill("Java").build();
            assertThat(kinds(check("3 years of Java experience", java))).contains(Kind.YEARS);

            employed("Java Developer", "2023-01", "2025-12");

            assertThat(check("3 years of Java experience", java).problems()).isEmpty();
        }

        @Test
        @DisplayName("Verified evidence that states the years supports them, for its own subject only")
        void statedInEvidence() {
            EvidenceItem java = anEvidence().experience("4 years of Java experience").build();

            assertThat(check("3 years of Java experience", java).problems()).isEmpty();
            assertThat(kinds(check("5 years of Java experience", java))).contains(Kind.YEARS);
            assertThat(kinds(check("4 years of Python experience", java))).contains(Kind.YEARS);
        }
    }

    @Nested
    @Tag("V2")
    @DisplayName("certifications and degrees")
    class Credentials {

        private final EvidenceItem aws = anEvidence().skill("AWS").build();

        @ParameterizedTest
        @ValueSource(strings = {"AWS Certified Developer", "Certified in AWS", "Hold an AWS certification",
                "aws certified developer"})
        @DisplayName("a certification not in the profile is flagged")
        void lacked(String text) {
            assertThat(kinds(check(text, aws))).contains(Kind.CERTIFICATION);
        }

        @Test
        @DisplayName("a held certification is valid; an expired one, or another one, is not")
        void held() {
            profile.certification(Certification.of("AWS Certified Developer", "Amazon", YearMonth.of(2025, 1)));
            profile.certification(Certification.expiring("Oracle Certified Associate", "Oracle",
                    YearMonth.of(2020, 1), YearMonth.of(2023, 1)));

            assertThat(check("AWS Certified Developer", aws).problems()).isEmpty();
            assertThat(kinds(check("Oracle Certified Associate", aws))).contains(Kind.CERTIFICATION);
            assertThat(kinds(check("AWS Certified Developer and Certified Architect", aws)))
                    .contains(Kind.CERTIFICATION);
        }

        @Test
        @DisplayName("a certification known from the job is caught without the word certified")
        void namedByTheJob() {
            watched = Set.of("cissp");

            assertThat(kinds(check("AWS and Cissp", aws))).contains(Kind.NAME);
            assertThat(kinds(check("cissp and aws", aws))).contains(Kind.NAME);
        }

        @Test
        @DisplayName("a degree must be in the profile or evidence, at that level and completed")
        void degree() {
            assertThat(kinds(check("Bachelor's degree, AWS", aws))).contains(Kind.EDUCATION);
            profile.education(Education.between("Example University", "BS Computer Science", YearMonth.of(2020, 8),
                    YearMonth.of(2024, 6)));
            profile.education(Education.ongoing("Example University", "MS Data Science", YearMonth.of(2025, 8)));

            assertThat(kinds(check("Bachelor's degree, AWS", aws))).doesNotContain(Kind.EDUCATION);
            assertThat(kinds(check("PhD, AWS", aws))).contains(Kind.EDUCATION);
            assertThat(kinds(check("Master's degree, AWS", aws))).contains(Kind.EDUCATION);
            assertThat(kinds(check("Pursuing a master's degree, AWS", aws))).doesNotContain(Kind.EDUCATION);
        }
    }

    @Nested
    @DisplayName("employers, titles and dates")
    class History {

        private final EvidenceItem item = project(API);

        private void acmeAndGlobex() {
            profile.employment(Employment.between("Acme Corp", "Junior Developer", YearMonth.of(2025, 6),
                    YearMonth.of(2026, 3)));
            profile.employment(Employment.ongoing("Globex Inc", "Data Analyst", YearMonth.of(2026, 5)));
        }

        @Test
        @DisplayName("an employer not in the profile is flagged; one in it is valid, also without Corp")
        void employer() {
            acmeAndGlobex();

            assertThat(kinds(check(API + " at Initech", item))).contains(Kind.EMPLOYER);
            assertThat(check(API + " at Acme Corp", item).problems()).isEmpty();
            assertThat(check(API + " at Acme", item).problems()).isEmpty();
        }

        @Test
        @DisplayName("a product in the evidence is not an employer")
        void productIsNotEmployer() {
            EvidenceItem cloud = project("Deployed a payroll system to Google Cloud");

            assertThat(kinds(check("Deployed a payroll system at Google", cloud))).contains(Kind.EMPLOYER);
            assertThat(check("Deployed payroll system to Google Cloud", cloud).problems()).isEmpty();
        }

        @Test
        @DisplayName("a title must be one I held, at the employer the claim names")
        void title() {
            acmeAndGlobex();

            assertThat(kinds(check(API + " as a Junior Developer", item))).doesNotContain(Kind.TITLE);
            assertThat(kinds(check(API + " as a Software Architect", item))).contains(Kind.TITLE);
            assertThat(kinds(check(API + " as a Senior Developer", item))).contains(Kind.TITLE, Kind.UNSUPPORTED);
            assertThat(kinds(check(API + " as a Data Analyst at Acme Corp", item))).contains(Kind.TITLE);
            assertThat(kinds(check("Software Architect at Acme Corp, " + API, item))).contains(Kind.TITLE);
        }

        @Test
        @DisplayName("dates must be those of the employer the claim names, or be in the evidence")
        void dates() {
            acmeAndGlobex();

            assertThat(kinds(check(API + " at Acme Corp, June 2025 to March 2026", item))).isEmpty();
            assertThat(kinds(check(API + " at Acme Corp since January 2025", item))).containsExactly(Kind.DATE);
            assertThat(kinds(check(API + " at Acme Corp from 2025-06 to 2026-05", item))).containsExactly(Kind.DATE);
            assertThat(kinds(check(API + " at Acme Corp in 2021", item))).containsExactly(Kind.DATE);
            assertThat(kinds(check(API + " at Acme Corp, June 2025 to present", item))).containsExactly(Kind.DATE);
            assertThat(kinds(check(API + " at Globex, May 2026 to present", item))).isEmpty();
        }
    }

    @Nested
    @DisplayName("accomplishments and names")
    class Accomplishments {

        private final EvidenceItem item = project(API);

        @Test
        @Tag("SRS-41")
        @DisplayName("Scenario: \"Led a team of 12 engineers\" is flagged when no evidence supports it")
        void ledATeam() {
            assertThat(kinds(check("Led a team of 12 engineers", item)))
                    .contains(Kind.UNSUPPORTED, Kind.NUMBER, Kind.WORDING);
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', textBlock = """
                Led the build of a REST API for inventory tracking          | UNSUPPORTED
                Built an award-winning REST API for inventory tracking      | UNSUPPORTED
                Improved inventory tracking with a REST API                 | UNSUPPORTED
                Expert in Spring Boot and PostgreSQL                        | UNSUPPORTED
                Built a REST API for inventory tracking for 500 users       | NUMBER
                Built five REST APIs for inventory tracking                 | NUMBER
                Built a REST API for thousands of inventory items           | NUMBER
                Built a REST API for inventory tracking with Docker         | NAME
                Built a REST API for inventory tracking in Spring Boot 3    | NUMBER
                Fluent conversation in many foreign languages               | WORDING
                """)
        @DisplayName("what the evidence does not say is flagged")
        void added(String text, Kind expected) {
            assertThat(kinds(check(text, item))).contains(expected);
        }

        @Test
        @DisplayName("a longer name does not support a shorter one: JavaScript is not Java")
        void names() {
            assertThat(kinds(check("Web pages in Java", project("Web pages in JavaScript")))).contains(Kind.NAME);
        }

        @Test
        @DisplayName("a known technology is caught in lower case and as the first word")
        void watchedNames() {
            watched = Set.of("Docker", "Spring Boot");

            assertThat(kinds(check("built an inventory tracking api with docker", item))).contains(Kind.NAME);
            assertThat(kinds(check("Docker, Spring Boot, inventory tracking", item))).contains(Kind.NAME);
            assertThat(check("Spring Boot, inventory tracking", item).problems()).isEmpty();
        }

        @Test
        @DisplayName("only linked evidence supports a claim, not other items in the knowledge base")
        void linkedOnly() {
            stored.add(anEvidence().skill("Docker").build());

            assertThat(kinds(check(API + " and Docker", item))).contains(Kind.NAME);
        }

        @Test
        @DisplayName("hidden characters do not hide a word")
        void hiddenCharacters() {
            assertThat(kinds(check("L\u200Bed the build of a REST API for inventory tracking", item)))
                    .contains(Kind.UNSUPPORTED);
        }

        @Test
        @DisplayName("each problem says what is wrong in words")
        void messages() {
            assertThat(check(API + " for 500 users with Docker", item).problems()).extracting(ClaimProblem::message)
                    .containsExactly("The number 500 is not in the linked evidence",
                            "\"Docker\" is not in the linked evidence or your profile");
        }
    }
}
