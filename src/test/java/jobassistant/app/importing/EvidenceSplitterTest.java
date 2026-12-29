package jobassistant.app.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.time.YearMonth;
import jobassistant.app.importing.EvidenceSplitter.Candidate;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Rules that turn a document's text into candidate evidence and profile suggestions (SRS-7, SRS-12). */
@Tag("unit")
@Tag("SRS-7")
@DisplayName("Evidence splitter")
class EvidenceSplitterTest {

    private static EvidenceSplitter.Split split(String text) {
        return EvidenceSplitter.split(text);
    }

    @Nested
    @DisplayName("Sections")
    class Sections {

        @Test
        @DisplayName("each bullet under a heading becomes an item of the heading's type")
        void bulletsBecomeItems() {
            EvidenceSplitter.Split split = split("""
                    PROJECTS
                    • Library booking app in JavaFX
                    - Budget tracker in Kotlin
                    """);

            assertThat(split.candidates()).extracting(Candidate::type, Candidate::text).containsExactly(
                    tuple(EvidenceType.PROJECT, "Library booking app in JavaFX"),
                    tuple(EvidenceType.PROJECT, "Budget tracker in Kotlin"));
        }

        @Test
        @DisplayName("headings are recognized in any case, with or without a colon")
        void headingVariants() {
            EvidenceSplitter.Split split = split("""
                    Work Experience:
                    * Wrote tests
                    duties and responsibilities
                    1. Maintained the ticket tracker
                    """);

            assertThat(split.candidates()).extracting(Candidate::type)
                    .containsExactly(EvidenceType.EXPERIENCE, EvidenceType.EXPERIENCE);
        }

        @Test
        @DisplayName("a wrapped bullet is joined to its first line, and a blank line ends it")
        void wrappedBullet() {
            EvidenceSplitter.Split split = split("""
                    EXPERIENCE
                    • Built a REST API for inventory
                      tracking with Spring Boot

                    Wrote the deployment guide
                    """);

            assertThat(split.candidates()).extracting(Candidate::text).containsExactly(
                    "Built a REST API for inventory tracking with Spring Boot", "Wrote the deployment guide");
        }

        @Test
        @DisplayName("text before the first heading, and under summary or references, is not evidence")
        void ignoredParts() {
            EvidenceSplitter.Split split = split("""
                    Jordan Reyes
                    Junior developer
                    SUMMARY
                    I like clean code.
                    SKILLS
                    Java
                    REFERENCES
                    Available on request
                    """);

            assertThat(split.candidates()).extracting(Candidate::text).containsExactly("Java");
        }

        @Test
        @DisplayName("contact details are never evidence, wherever they appear")
        void contactLinesDropped() {
            EvidenceSplitter.Split split = split("""
                    PROJECTS
                    jordan.reyes@example.com
                    +63 912 345 6789
                    https://github.com/example
                    Budget tracker
                    """);

            assertThat(split.candidates()).extracting(Candidate::text).containsExactly("Budget tracker");
        }

        @Test
        @DisplayName("a document with no known heading yields nothing and says so")
        void noSections() {
            EvidenceSplitter.Split split = split("Dear hiring manager,\nI am writing to apply.\n");

            assertThat(split.sectionsFound()).isFalse();
            assertThat(split.candidates()).isEmpty();
        }

        @Test
        @DisplayName("repeated items are kept once")
        void repeats() {
            EvidenceSplitter.Split split = split("SKILLS\nJava, SQL\nTECHNICAL SKILLS\njava\n");

            assertThat(split.candidates()).extracting(Candidate::text).containsExactly("Java", "SQL");
        }

        @Test
        @DisplayName("an item longer than the store allows is split at a sentence end")
        void longItem() {
            String sentence = "Wrote part of a long description. ";
            EvidenceSplitter.Split split = split("EXPERIENCE\n" + sentence.repeat(200) + "\n");

            assertThat(split.candidates()).hasSizeGreaterThan(1)
                    .allSatisfy(candidate -> assertThat(candidate.text().length())
                            .isLessThanOrEqualTo(EvidenceSplitter.MAX_ITEM_LENGTH)
                            .isPositive())
                    .allSatisfy(candidate -> assertThat(candidate.text()).endsWith("."));
        }
    }

    @Nested
    @DisplayName("Skills")
    class Skills {

        @Test
        @DisplayName("a skills line is split on commas, semicolons and bars, dropping a label")
        void splitsList() {
            EvidenceSplitter.Split split = split("""
                    SKILLS
                    Languages: Java, Python; SQL
                    Tools | Git | Docker
                    """);

            assertThat(split.candidates()).extracting(Candidate::type).containsOnly(EvidenceType.SKILL);
            assertThat(split.candidates()).extracting(Candidate::text)
                    .containsExactly("Java", "Python", "SQL", "Tools", "Git", "Docker");
        }
    }

    @Nested
    @Tag("SRS-12")
    @DisplayName("Profile suggestions")
    class Suggestions {

        @Test
        @DisplayName("an experience line with a date range suggests an employment and is not itself evidence")
        void employment() {
            EvidenceSplitter.Split split = split("""
                    EXPERIENCE
                    Junior Developer, Acme Corp | Jun 2025 - Mar 2026
                    • Built a REST API
                    """);

            assertThat(split.suggestions()).containsExactly(Employment.between(
                    "Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3)));
            assertThat(split.candidates()).extracting(Candidate::text).containsExactly("Built a REST API");
        }

        @Test
        @DisplayName("\"title at employer\" with an open end suggests a current employment")
        void currentEmployment() {
            EvidenceSplitter.Split split = split("EXPERIENCE\nDeveloper at Beta Inc, 2026-04 to Present\n");

            assertThat(split.suggestions()).containsExactly(
                    Employment.ongoing("Beta Inc", "Developer", YearMonth.of(2026, 4)));
        }

        @Test
        @DisplayName("an education line suggests an education and is also evidence")
        void education() {
            EvidenceSplitter.Split split = split("EDUCATION\nBS Computer Science, State University | 08/2021 – 05/2025\n");

            assertThat(split.suggestions()).containsExactly(Education.between(
                    "State University", "BS Computer Science", YearMonth.of(2021, 8), YearMonth.of(2025, 5)));
            assertThat(split.candidates()).extracting(Candidate::type, Candidate::text).containsExactly(
                    tuple(EvidenceType.EDUCATION, "BS Computer Science, State University | 08/2021 – 05/2025"));
        }

        @Test
        @DisplayName("a certification line with name, issuer and month suggests a certification")
        void certification() {
            EvidenceSplitter.Split split = split("""
                    CERTIFICATIONS
                    Oracle Certified Associate Java SE 8, Oracle, January 2026
                    CCNA - Cisco (Feb 2026, expires Feb 2029)
                    First aid training
                    """);

            assertThat(split.suggestions()).containsExactly(
                    Certification.of("Oracle Certified Associate Java SE 8", "Oracle", YearMonth.of(2026, 1)),
                    Certification.expiring("CCNA", "Cisco", YearMonth.of(2026, 2), YearMonth.of(2029, 2)));
            assertThat(split.candidates()).extracting(Candidate::type).containsOnly(EvidenceType.CERTIFICATION)
                    .hasSize(3);
        }

        @Test
        @DisplayName("a line whose parts or dates cannot be read gives no suggestion")
        void unreadable() {
            EvidenceSplitter.Split split = split("""
                    EXPERIENCE
                    Freelance work 2021 - 2023
                    EDUCATION
                    State University | Aug 2021 - May 2020
                    """);

            assertThat(split.suggestions()).isEmpty();
        }
    }
}
