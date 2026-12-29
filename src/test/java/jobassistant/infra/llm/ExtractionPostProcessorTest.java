package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import jobassistant.domain.job.WorkArrangement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("unit")
@DisplayName("Extraction post-processor")
class ExtractionPostProcessorTest {

    private static final String DESCRIPTION = """
            Full-Stack Developer - Remote
            Requirements:
            - 3 years building web applications with Node.js and Express
            - Experience with PostgreSQL
            - Authentication and authorization
            Nice to have: GraphQL.
            Apply by January 10, 2027.
            """;

    private final ExtractionPostProcessor processor = new ExtractionPostProcessor(TechnologyDictionary.load());

    private static ExtractedJobRequirements raw(List<String> requiredSkills, List<String> requiredTechnologies,
            List<String> requiredQualifications, int years, String deadline) {
        return new ExtractedJobRequirements(requiredSkills, requiredTechnologies, List.of(), List.of("GraphQL"),
                requiredQualifications, List.of(), years, WorkArrangement.REMOTE, deadline);
    }

    @Test
    @Tag("SRS-32")
    @DisplayName("drops items that are not in the description and reports them")
    void dropsUngrounded() {
        var result = processor.process(DESCRIPTION, raw(
                List.of("authentication", "REST API design"), List.of("Node.js", "Kubernetes"),
                List.of("Bachelor's degree in Computer Science"), 3, "2027-01-10"));

        ExtractedJobRequirements out = result.requirements();
        assertThat(out.requiredSkills()).containsExactly("authentication");
        assertThat(out.requiredTechnologies()).containsExactly("Node.js");
        assertThat(out.requiredQualifications()).isEmpty();
        assertThat(result.dropped()).containsExactly(
                "requiredSkills: REST API design",
                "requiredTechnologies: Kubernetes",
                "requiredQualifications: Bachelor's degree in Computer Science");
    }

    @Test
    @Tag("SRS-21")
    @DisplayName("moves known technologies out of the skills list without duplicating them")
    void movesTechnologies() {
        var result = processor.process(DESCRIPTION, raw(
                List.of("Node.js", "Express", "PostgreSQL", "authentication"), List.of("Node.js"),
                List.of(), 3, "2027-01-10"));

        assertThat(result.requirements().requiredSkills()).containsExactly("authentication");
        assertThat(result.requirements().requiredTechnologies()).containsExactly("Node.js", "Express", "PostgreSQL");
        assertThat(result.moved()).containsExactly("Express", "PostgreSQL");
    }

    @Test
    @Tag("SRS-21")
    @DisplayName("takes deadline and years from the text when the text states them")
    void textFieldsWin() {
        var result = processor.process(DESCRIPTION, raw(List.of(), List.of(), List.of(), -1, "NOT_STATED"));

        assertThat(result.requirements().deadlineDate()).contains(LocalDate.of(2027, 1, 10));
        assertThat(result.requirements().minimumYears()).hasValue(3);
    }

    @Test
    @Tag("SRS-22")
    @DisplayName("keeps the model's deadline and years when the text has none it can parse")
    void modelFieldsKept() {
        var result = processor.process("Java developer. Proven experience required.",
                raw(List.of(), List.of(), List.of(), 2, "2027-05-01"));

        assertThat(result.requirements().minimumYears()).hasValue(2);
        assertThat(result.requirements().deadline()).isEqualTo("2027-05-01");
    }

    @Test
    @DisplayName("leaves already clean output unchanged")
    void cleanOutputUnchanged() {
        var clean = raw(List.of("authentication"), List.of("Node.js", "Express", "PostgreSQL"),
                List.of(), 3, "2027-01-10");

        var result = processor.process(DESCRIPTION, clean);

        assertThat(result.requirements()).isEqualTo(clean);
        assertThat(result.dropped()).isEmpty();
        assertThat(result.moved()).isEmpty();
    }

    @ParameterizedTest(name = "{1} for \"{0}\" becomes {2}")
    @CsvSource(delimiter = '|', textBlock = """
            Join our product team to build interfaces. | HYBRID     | NOT_STATED
            Join our product team to build interfaces. | REMOTE     | NOT_STATED
            Join our product team to build interfaces. | ONSITE     | NOT_STATED
            Work setup: Hybrid.                        | HYBRID     | HYBRID
            2 days remote, 3 days in the office.       | HYBRID     | HYBRID
            Work from home.                            | REMOTE     | REMOTE
            Monday to Friday, at our office.           | ONSITE     | ONSITE
            On-site in Cebu.                           | ONSITE     | ONSITE
            On-site in Cebu.                           | REMOTE     | NOT_STATED
            Support for hybrid cloud.                  | NOT_STATED | NOT_STATED
            """)
    @Tag("SRS-22")
    @DisplayName("a work arrangement with no wording for it in the text is not stated")
    void ungroundedArrangement(String description, WorkArrangement read, WorkArrangement expected) {
        var raw = new ExtractedJobRequirements(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), -1,
                read, "NOT_STATED");

        assertThat(processor.process(description, raw).requirements().workArrangement()).isEqualTo(expected);
    }
}
