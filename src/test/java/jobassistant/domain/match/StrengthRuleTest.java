package jobassistant.domain.match;

import static jobassistant.domain.match.MatchStrength.MISSING;
import static jobassistant.domain.match.MatchStrength.PARTIAL;
import static jobassistant.domain.match.MatchStrength.STRONG;
import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;

import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Assumption A6 as refined in decision 0011. */
@Tag("unit")
@Tag("SRS-31")
@DisplayName("Match strength")
class StrengthRuleTest {

    private static MatchStrength of(RequirementCategory category, String requirement, EvidenceItem evidence,
            double similarity) {
        return StrengthRule.strength(JobRequirement.required(category, requirement), evidence, similarity);
    }

    @Test
    @DisplayName("a skill: Strong from 0.75, Partial from 0.66, Missing under that")
    void skillThresholds() {
        EvidenceItem evidence = anEvidence().project("Presented results to clients").build();

        assertThat(of(RequirementCategory.SKILL, "communication", evidence, 0.75)).isEqualTo(STRONG);
        assertThat(of(RequirementCategory.SKILL, "communication", evidence, 0.749)).isEqualTo(PARTIAL);
        assertThat(of(RequirementCategory.SKILL, "communication", evidence, 0.66)).isEqualTo(PARTIAL);
        assertThat(of(RequirementCategory.SKILL, "communication", evidence, 0.659)).isEqualTo(MISSING);
    }

    @Test
    @DisplayName("an exact name in the evidence is Strong whatever the similarity")
    void exactName() {
        EvidenceItem evidence = anEvidence().project("School event site using React and Tailwind CSS").build();

        assertThat(of(RequirementCategory.TECHNOLOGY, "React", evidence, 0.4)).isEqualTo(STRONG);
        assertThat(of(RequirementCategory.SKILL, "event", evidence, 0.1)).isEqualTo(STRONG);
    }

    @Test
    @Tag("SRS-38")
    @DisplayName("a technology is never Strong by similarity: Golang is not Python")
    void technologyNeedsItsName() {
        EvidenceItem python = anEvidence().skill("Python").build();

        assertThat(of(RequirementCategory.TECHNOLOGY, "Golang", python, 0.75)).isEqualTo(MISSING);
        assertThat(of(RequirementCategory.TECHNOLOGY, "Postgres", anEvidence().skill("PostgreSQL").build(), 0.93))
                .isEqualTo(PARTIAL);
    }

    @Test
    @DisplayName("a technology named without the required version is Partial")
    void otherVersion() {
        assertThat(of(RequirementCategory.TECHNOLOGY, "Java 17", anEvidence().skill("Java").build(), 0.5))
                .isEqualTo(PARTIAL);
        assertThat(of(RequirementCategory.TECHNOLOGY, "Java 17", anEvidence().skill("Java 17").build(), 0.5))
                .isEqualTo(STRONG);
    }

    @Test
    @Tag("SRS-32")
    @Tag("V2")
    @DisplayName("a qualification is supported only by education and certifications")
    void qualificationEvidence() {
        String wanted = "AWS Certified Developer";

        assertThat(of(RequirementCategory.QUALIFICATION, wanted, anEvidence().skill("AWS developer").build(), 0.9))
                .isEqualTo(MISSING);
        assertThat(of(RequirementCategory.QUALIFICATION, wanted,
                anEvidence().project("Studied for the AWS Certified Developer exam").build(), 0.9)).isEqualTo(MISSING);
        assertThat(of(RequirementCategory.QUALIFICATION, wanted,
                anEvidence().certification("Oracle Certified Associate").build(), 0.67)).isEqualTo(MISSING);
        assertThat(of(RequirementCategory.QUALIFICATION, wanted,
                anEvidence().certification("AWS Certified Developer, 2026").build(), 0.67)).isEqualTo(STRONG);
        assertThat(of(RequirementCategory.QUALIFICATION, "Bachelor's degree in Computer Science",
                anEvidence().education("BS Information Technology").build(), 0.99)).isEqualTo(PARTIAL);
    }
}
