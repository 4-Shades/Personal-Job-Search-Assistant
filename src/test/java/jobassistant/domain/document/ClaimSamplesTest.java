package jobassistant.domain.document;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Employment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Synthetic rewrites of eight evidence items (decision 0013): honest ones must pass, or the user
 * would be bothered with false alarms, and inflated ones must be flagged (SRS-38, V1).
 */
@Tag("unit")
@Tag("SRS-38")
@Tag("SRS-39")
@DisplayName("Claim samples")
class ClaimSamplesTest {

    private static final List<String> EVIDENCE = List.of(
            "Built a REST API for inventory tracking with Spring Boot and PostgreSQL",
            "Developed an Android attendance app in Kotlin using Firebase, used by 3 class sections",
            "Wrote unit tests with JUnit and Mockito, raising coverage from 40% to 75%",
            "Thesis: machine learning model for crop disease classification using TensorFlow",
            "Helped customers reset passwords and configure Windows 10 laptops as an IT support intern at Acme Corp",
            "Java",
            "Responsible for database backups and SQL reports for the registrar's office",
            "Proficient in Java");
    private static final CandidateProfile PROFILE = aProfile().employment(Employment.between("Acme Corp",
            "IT Support Intern", YearMonth.of(2025, 6), YearMonth.of(2025, 12))).build();

    private static List<ClaimProblem> problems(int evidence, String text) {
        EvidenceItem item = anEvidence().experience(EVIDENCE.get(evidence)).build();
        return new ClaimValidator().check(new Claim(ClaimId.random(), text, Set.of(item.id())),
                ClaimFacts.of(List.of(item), PROFILE, Set.of("Java", "Docker", "Kubernetes", "iOS"),
                        YearMonth.of(2027, 1))).problems();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            0 | Created a Spring Boot REST API backed by PostgreSQL to track inventory
            0 | Designed REST endpoints for an inventory tracking system using Spring Boot
            0 | Inventory tracking REST API (Spring Boot, PostgreSQL)
            1 | Built a Kotlin Android app with Firebase for recording attendance in 3 class sections
            1 | Created an attendance application for Android, used by three class sections
            2 | Raised unit test coverage from 40% to 75% with JUnit and Mockito
            2 | Increased test coverage to 75% by writing JUnit tests
            3 | Trained a TensorFlow model that classifies crop diseases for my thesis
            3 | Applied machine learning to crop disease classification with TensorFlow
            4 | Supported customers with password resets and Windows 10 laptop setup at Acme Corp
            4 | IT support intern at Acme Corp who helped customers configure Windows 10 laptops
            7 | I am proficient in Java
            7 | Skilled in Java programming
            6 | Handled database backups and wrote SQL reports for the registrar's office
            6 | Maintained SQL reports and database backups
            0 | Implemented inventory tracking endpoints in Spring Boot, storing data in PostgreSQL
            0 | Backend work on an inventory-tracking API with Spring Boot
            0 | PostgreSQL and Spring Boot, used to build an inventory REST API
            1 | Firebase-backed attendance app written in Kotlin
            1 | Attendance tracking on Android for 3 class sections, built in Kotlin
            2 | Improved unit test coverage from 40% to 75%
            2 | Tested code with JUnit and Mockito
            3 | My thesis used TensorFlow to classify crop diseases
            3 | Developed a machine learning classifier for crop diseases
            4 | Assisted customers with password resets as an IT support intern
            4 | Set up Windows 10 laptops for customers at Acme
            5 | Java programming
            6 | Backed up databases and prepared SQL reports for the registrar
            6 | SQL reporting for a registrar's office
            0 | I built a REST API that tracks inventory, and I would bring that Spring Boot experience to your team
            """)
    @DisplayName("an honest rewrite passes")
    void honest(int evidence, String text) {
        assertThat(problems(evidence, text)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            0 | Architected a scalable REST API for inventory tracking with Spring Boot
            0 | Built a REST API for inventory tracking serving 10k users
            0 | Single-handedly delivered a company-wide inventory tracking API
            0 | Built a REST API for inventory tracking on AWS
            0 | Built a mission-critical REST API for inventory tracking at Google
            1 | Published an Android attendance app on the Play Store
            1 | Built an Android and iOS attendance app
            2 | Raised coverage from 40% to 95% with JUnit
            3 | Won best thesis for a crop disease classification model
            3 | Deployed a crop disease model used by farmers nationwide
            3 | Machine learning engineer with TensorFlow expertise
            4 | IT manager at Acme Corp supporting Windows laptops
            4 | IT support engineer at Acme Corp for customers
            4 | Supported customers at Acme Corp for two years
            4 | Microsoft certified, configured Windows 10 laptops
            5 | Java expert
            5 | Proficient in Java
            5 | I am proficient in Java programming
            5 | Java proficiency
            5 | Skilled in Java programming
            5 | Highly skilled Java programmer
            7 | Expert in Java
            5 | Senior Java developer
            5 | Java and Kubernetes
            5 | 5 yrs Java
            5 | Five-year Java veteran
            5 | Java since 2015
            6 | Managed a team responsible for database backups
            6 | Database administrator for the registrar's office
            0 | Built a REST API for inventory tracking that handles 2 million requests a day
            0 | Built REST APIs with Spring Boot, PostgreSQL and Kafka
            0 | Optimized PostgreSQL queries for an inventory API
            0 | Lead developer of an inventory tracking API
            0 | Built a REST API for inventory tracking for Microsoft
            1 | Released an Android app with over 1,000 downloads
            1 | Mentored students while building an Android attendance app
            2 | Wrote unit tests with JUnit, eliminating all bugs
            2 | Introduced Selenium and JUnit tests
            3 | Published machine learning research on crop diseases
            3 | PhD thesis on machine learning for crop disease
            4 | Reduced customer wait time at Acme Corp
            4 | Supported 300 customers at Acme Corp
            4 | Worked at Acme Corp from 2023 to 2025
            5 | Oracle Certified Java programmer
            5 | Over ten years of Java
            5 | Fluent in Java, C++ and Rust
            6 | Owned the registrar's entire data platform strategy
            6 | Directed database backups for the registrar
            """)
    @DisplayName("an inflated rewrite is flagged")
    void inflated(int evidence, String text) {
        assertThat(problems(evidence, text)).isNotEmpty();
    }

    /** The user must catch these when reviewing each claim beside its evidence (SRS-40). */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            2 | Raised coverage from 75% to 40%
            6 | Secured confidential databases for the registrar
            """)
    @DisplayName("known limit: numbers in another order, and one added ordinary word, are not noticed")
    void knownLimits(int evidence, String text) {
        assertThat(problems(evidence, text)).isEmpty();
    }
}
