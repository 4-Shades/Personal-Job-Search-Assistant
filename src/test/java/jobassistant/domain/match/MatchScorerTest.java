package jobassistant.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * TDD.md test list 6.1 and the hand-calculated V7 cases. BDD.md section 7.
 *
 * <p>Deferred to phase 16, where factor values are computed from evidence: Verified-only
 * evidence (SRS-27), no requirement counted in both S and T, and a confirmed item changing
 * the score.
 */
@Tag("unit")
@Tag("SRS-92")
@DisplayName("Match scorer")
class MatchScorerTest {

    private static final double EXACT = 1e-9;

    private final MatchScorer scorer = new MatchScorer(Weights.defaults());

    private static FactorValues experienceNotStated() {
        return FactorValues.builder()
                .skills(0.8).technology(0.5).experienceNotStated()
                .projects(0.6).career(1.0).build();
    }

    @Nested
    @Tag("SRS-26")
    @Tag("V7")
    @DisplayName("Scenario: the score uses the weighted formula")
    class Formula {

        @Test
        @DisplayName("computes the weighted score when every factor is stated (75.5)")
        void computesWeightedScore() {
            MatchResult result = scorer.score(FactorValues.of(0.8, 0.5, 1.0, 0.6, 1.0));

            assertThat(result.score()).hasValueCloseTo(75.5, within(EXACT));
            assertThat(result.excluded()).isEmpty();
        }

        @ParameterizedTest(name = "all {0} gives {1}")
        @DisplayName("Scenario outline: the score stays within 0 to 100")
        @CsvSource({"0.0, 0.0, 0.0", "1.0, 100.0, 100.0"})
        void staysWithinBounds(double value, double expected, String shown) {
            MatchResult result = scorer.score(FactorValues.of(value, value, value, value, value));

            assertThat(result.score()).hasValueCloseTo(expected, within(EXACT));
            assertThat(result.score().getAsDouble()).isBetween(0.0, 100.0);
            assertThat(result.displayScore()).isEqualTo(shown);
        }

        @Test
        @DisplayName("uses the configured weights")
        void usesConfiguredWeights() {
            var equal = new MatchScorer(Weights.of(0.20, 0.20, 0.20, 0.20, 0.20));

            MatchResult result = equal.score(FactorValues.of(0.8, 0.5, 1.0, 0.6, 1.0));

            assertThat(result.score()).hasValueCloseTo(78.0, within(EXACT));
        }
    }

    @Nested
    @Tag("SRS-28")
    @Tag("V7")
    @DisplayName("Scenario: an unstated factor is excluded and the rest rescaled")
    class Exclusion {

        @Test
        @DisplayName("excludes an unstated factor and rescales the other weights (69.375)")
        void rescalesWhenFactorNotStated() {
            MatchResult result = scorer.score(experienceNotStated());

            assertThat(result.score()).hasValueCloseTo(69.375, within(EXACT));
            assertThat(result.weightUsed(Factor.SKILLS)).isCloseTo(0.375, within(EXACT));
            assertThat(result.weightUsed(Factor.TECHNOLOGY)).isCloseTo(0.3125, within(EXACT));
            assertThat(result.weightUsed(Factor.EXPERIENCE)).isZero();
            assertThat(result.weightUsed(Factor.PROJECTS)).isCloseTo(0.1875, within(EXACT));
            assertThat(result.weightUsed(Factor.CAREER)).isCloseTo(0.125, within(EXACT));
        }

        @Test
        @DisplayName("reports which factors were excluded, for display")
        void reportsExcludedFactors() {
            MatchResult result = scorer.score(FactorValues.builder()
                    .skills(0.8).technologyNotStated().experienceNotStated()
                    .projects(0.6).careerNotStated().build());

            assertThat(result.excluded())
                    .containsExactly(Factor.TECHNOLOGY, Factor.EXPERIENCE, Factor.CAREER);
        }

        @Test
        @DisplayName("uses the whole weight for the only stated factor (40)")
        void onlyOneFactorStated() {
            MatchResult result = scorer.score(FactorValues.builder()
                    .skillsNotStated().technology(0.4).experienceNotStated()
                    .projectsNotStated().careerNotStated().build());

            assertThat(result.score()).hasValueCloseTo(40.0, within(EXACT));
            assertThat(result.weightUsed(Factor.TECHNOLOGY)).isCloseTo(1.0, within(EXACT));
            assertThat(result.displayScore()).isEqualTo("40.0");
        }

        @Test
        @DisplayName("returns \"Not scorable\" rather than dividing by zero when nothing is stated")
        void nothingStatedIsNotScorable() {
            MatchResult result = scorer.score(FactorValues.builder()
                    .skillsNotStated().technologyNotStated().experienceNotStated()
                    .projectsNotStated().careerNotStated().build());

            assertThat(result.isScorable()).isFalse();
            assertThat(result.score()).isEmpty();
            assertThat(result.displayScore()).isEqualTo("Not scorable");
            assertThat(result.excluded()).containsExactly(Factor.values());
        }

        @Test
        @DisplayName("is not scorable when every stated factor has weight 0")
        void statedFactorsWithZeroWeightAreNotScorable() {
            var skillsOnly = new MatchScorer(Weights.of(1.0, 0.0, 0.0, 0.0, 0.0));

            MatchResult result = skillsOnly.score(FactorValues.builder()
                    .skillsNotStated().technology(0.4).experience(1.0)
                    .projects(0.6).career(1.0).build());

            assertThat(result.isScorable()).isFalse();
            assertThat(result.displayScore()).isEqualTo("Not scorable");
        }
    }

    @Nested
    @Tag("SRS-69")
    @DisplayName("Scenario: the score explains itself")
    class Explanation {

        @Test
        @DisplayName("lists each factor value, weight used and contribution, and the contributions total M")
        void contributionsTotalTheScore() {
            MatchResult result = scorer.score(experienceNotStated());

            assertThat(result.contributions()).extracting(FactorContribution::factor)
                    .containsExactly(Factor.values());
            FactorContribution skills = result.contribution(Factor.SKILLS);
            assertThat(skills.value()).hasValue(0.8);
            assertThat(skills.configuredWeight()).isEqualTo(0.30);
            assertThat(skills.weightUsed()).isCloseTo(0.375, within(EXACT));
            assertThat(skills.points()).isCloseTo(30.0, within(EXACT));
            double total = result.contributions().stream().mapToDouble(FactorContribution::points).sum();
            assertThat(total).isCloseTo(result.score().getAsDouble(), within(EXACT));
        }

        @Test
        @DisplayName("an excluded factor is listed with no value and no contribution")
        void excludedFactorIsListed() {
            FactorContribution experience = scorer.score(experienceNotStated())
                    .contribution(Factor.EXPERIENCE);

            assertThat(experience.isExcluded()).isTrue();
            assertThat(experience.value()).isEmpty();
            assertThat(experience.configuredWeight()).isEqualTo(0.20);
            assertThat(experience.weightUsed()).isZero();
            assertThat(experience.points()).isZero();
        }
    }

    @Nested
    @Tag("SRS-26")
    @DisplayName("Rounding (A1)")
    class Rounding {

        @Test
        @DisplayName("rounds to one decimal only for display: 69.375 is kept and shown as 69.4")
        void roundsOnlyForDisplay() {
            MatchResult result = scorer.score(experienceNotStated());

            assertThat(result.score()).hasValue(69.375);
            assertThat(result.displayScore()).isEqualTo("69.4");
        }

        @ParameterizedTest(name = "{0} is shown as {1}")
        @DisplayName("rounds half up, ignoring floating-point noise")
        @CsvSource({
            "75.5, 75.5",
            "69.375, 69.4",
            "69.45, 69.5",
            "69.44999999999999, 69.5",
            "0.30000000000000004, 0.3",
            "0, 0.0",
            "100, 100.0",
        })
        void roundsHalfUp(double score, String shown) {
            assertThat(ScoreRounding.oneDecimal(score)).isEqualTo(shown);
        }
    }
}
