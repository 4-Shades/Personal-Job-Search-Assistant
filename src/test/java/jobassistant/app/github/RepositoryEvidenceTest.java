package jobassistant.app.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.importing.EvidenceSplitter.Candidate;
import jobassistant.app.port.RepositoryDetails;
import jobassistant.domain.evidence.EvidenceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** A selected repository becomes a project item and skill items (SRS-5). */
@Tag("unit")
@Tag("SRS-5")
@DisplayName("Repository evidence")
class RepositoryEvidenceTest {

    private static Map<String, Long> languages(Object... nameAndBytes) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (int i = 0; i < nameAndBytes.length; i += 2) {
            map.put((String) nameAndBytes[i], ((Number) nameAndBytes[i + 1]).longValue());
        }
        return map;
    }

    @Test
    @DisplayName("the project item names the repository with its description, languages and topics")
    void projectItem() {
        RepositoryDetails alpha = new RepositoryDetails("jreyes-dev/alpha", "alpha", Optional.of("Inventory REST API"),
                List.of("spring-boot", "rest-api"), languages("Java", 90_000, "Shell", 8_500, "Dockerfile", 1_500),
                Optional.of("# Alpha\nBuilt with Spring Boot."));

        assertThat(RepositoryEvidence.candidates(alpha)).extracting(Candidate::type, Candidate::text).containsExactly(
                tuple(EvidenceType.PROJECT,
                        "alpha: Inventory REST API. Languages: Java, Shell. Topics: spring-boot, rest-api"),
                tuple(EvidenceType.SKILL, "Java"),
                tuple(EvidenceType.SKILL, "Shell"));
    }

    @Test
    @DisplayName("languages under 5% of the code are left out, and at most five are kept")
    void languageShare() {
        RepositoryDetails many = new RepositoryDetails("a/b", "b", Optional.of("Many"), List.of(),
                languages("A", 20, "B", 20, "C", 20, "D", 15, "E", 15, "F", 6, "G", 4), Optional.empty());

        assertThat(RepositoryEvidence.candidates(many)).filteredOn(c -> c.type() == EvidenceType.SKILL)
                .extracting(Candidate::text).containsExactly("A", "B", "C", "D", "E");
    }

    @Test
    @DisplayName("without a description, the first paragraph of the README is used, without Markdown")
    void readmeParagraph() {
        RepositoryDetails gamma = new RepositoryDetails("jreyes-dev/gamma", "gamma", Optional.empty(), List.of(),
                languages("Kotlin", 4_000), Optional.of("# Gamma\n\n[![build](https://example.com/b.svg)](https://x)\n\n"
                        + "A **budget tracker** for Android,\nwritten in [Kotlin](https://kotlinlang.org).\n\nMore."));

        assertThat(RepositoryEvidence.candidates(gamma).get(0).text())
                .isEqualTo("gamma: A budget tracker for Android, written in Kotlin. Languages: Kotlin");
    }

    @Test
    @DisplayName("a long README paragraph is cut at a word, under 300 characters")
    void longReadme() {
        RepositoryDetails repo = new RepositoryDetails("a/long", "long", Optional.empty(), List.of(), Map.of(),
                Optional.of("word ".repeat(200)));

        String text = RepositoryEvidence.candidates(repo).get(0).text();
        assertThat(text).startsWith("long: word word").endsWith("word...");
        assertThat(text.length()).isLessThanOrEqualTo("long: ".length() + RepositoryEvidence.MAX_SUMMARY + 3);
    }

    @Test
    @DisplayName("with nothing but a name, the project item is the name")
    void nameOnly() {
        RepositoryDetails bare = new RepositoryDetails("a/bare", "bare", Optional.of("  "), List.of(), Map.of(),
                Optional.empty());

        assertThat(RepositoryEvidence.candidates(bare)).extracting(Candidate::text).containsExactly("bare");
    }
}
