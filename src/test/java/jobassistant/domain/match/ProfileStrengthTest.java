package jobassistant.domain.match;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Degrees and certifications in the profile support qualifications too (decision 0012). */
@Tag("unit")
@Tag("SRS-31")
@DisplayName("Match strength of profile fields")
class ProfileStrengthTest {

    private static final YearMonth TODAY = YearMonth.of(2027, 1);
    private static final JobRequirement AWS =
            JobRequirement.required(RequirementCategory.QUALIFICATION, "AWS Certified Developer");
    private static final JobRequirement DEGREE =
            JobRequirement.required(RequirementCategory.QUALIFICATION, "BS Computer Science");

    private static MatchStrength strength(JobRequirement requirement, StructuredField field, double similarity) {
        return StrengthRule.strength(requirement, field, similarity, TODAY);
    }

    @Test
    @DisplayName("a named certification is Strong; similar wording is at most Partial")
    void certification() {
        assertThat(strength(AWS, Certification.of("AWS Certified Developer - Associate", "Amazon",
                YearMonth.of(2025, 3)), 0.9)).isEqualTo(MatchStrength.STRONG);
        assertThat(strength(AWS, Certification.of("AWS Developer", "Amazon", YearMonth.of(2025, 3)), 0.95))
                .isEqualTo(MatchStrength.PARTIAL);
        assertThat(strength(AWS, Certification.of("CCNA", "Cisco", YearMonth.of(2025, 3)), 0.5))
                .isEqualTo(MatchStrength.MISSING);
    }

    @Test
    @Tag("SRS-32")
    @DisplayName("an expired certification does not count; one that expires this month still does")
    void expiry() {
        assertThat(strength(AWS, Certification.expiring("AWS Certified Developer", "Amazon", YearMonth.of(2022, 1),
                YearMonth.of(2026, 12)), 1.0)).isEqualTo(MatchStrength.MISSING);
        assertThat(strength(AWS, Certification.expiring("AWS Certified Developer", "Amazon", YearMonth.of(2024, 1),
                TODAY), 1.0)).isEqualTo(MatchStrength.STRONG);
        assertThat(strength(AWS, Certification.of("AWS Certified Developer", "Amazon", YearMonth.of(2027, 2)), 1.0))
                .isEqualTo(MatchStrength.MISSING);
    }

    @Test
    @DisplayName("a degree in progress is at most Partial")
    void degreeInProgress() {
        assertThat(strength(DEGREE, Education.between("Example University", "BS Computer Science",
                YearMonth.of(2020, 8), YearMonth.of(2024, 6)), 1.0)).isEqualTo(MatchStrength.STRONG);
        assertThat(strength(DEGREE, new Education("Example University", "BS Computer Science",
                YearMonth.of(2024, 8), Optional.of(YearMonth.of(2028, 6))), 1.0)).isEqualTo(MatchStrength.PARTIAL);
        assertThat(strength(DEGREE, Education.ongoing("Example University", "BS Computer Science",
                YearMonth.of(2024, 8)), 1.0)).isEqualTo(MatchStrength.PARTIAL);
        assertThat(strength(DEGREE, Education.ongoing("Example University", "BS Computer Science",
                YearMonth.of(2027, 8)), 1.0)).isEqualTo(MatchStrength.MISSING);
    }

    @Test
    @DisplayName("employment is not a qualification, and a credential does not support a technology")
    void otherKinds() {
        assertThat(strength(DEGREE, Employment.ongoing("Example University", "BS Computer Science tutor",
                YearMonth.of(2024, 8)), 1.0)).isEqualTo(MatchStrength.MISSING);
        assertThat(strength(JobRequirement.required(RequirementCategory.TECHNOLOGY, "AWS"),
                Certification.of("AWS Certified Developer", "Amazon", YearMonth.of(2025, 3)), 1.0))
                .isEqualTo(MatchStrength.MISSING);
    }

    @Test
    @DisplayName("the strongest of evidence and profile decides the requirement's strength")
    void strongestDecides() {
        var degree = new ProfileMatch(Education.ongoing("Example University", "BS Computer Science",
                YearMonth.of(2024, 8)), MatchStrength.PARTIAL);

        RequirementMatch match = new RequirementMatch(DEGREE, List.of(), List.of(), List.of(degree));

        assertThat(match.strength()).isEqualTo(MatchStrength.PARTIAL);
        assertThat(match.missingRequired()).isFalse();
    }
}
