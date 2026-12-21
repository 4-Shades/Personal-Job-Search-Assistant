package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** R1 from the phase 2 spike: extracted items must come from the description. */
@Tag("unit")
@Tag("SRS-25")
@Tag("SRS-32")
@DisplayName("Grounding check")
class GroundingCheckTest {

    private static final String DESCRIPTION = """
            UI/UX Designer. Requirements: expert in Figma; create wireframes and
            high-fidelity prototypes; 2+ years designing web products; BS Computer Science
            or related course. Experience with Spring Boot and Node.js is a plus. CI/CD.
            Configure and document the design system.
            """;

    @ParameterizedTest(name = "\"{0}\" is grounded")
    @CsvSource(delimiter = ';', value = {
        "Figma",
        "FIGMA",
        "wireframing",
        "high-fidelity prototyping",
        "Spring Boot framework",
        "Node.js",
        "CI/CD pipelines",
        "Bachelor's degree in Computer Science",
        "Experience with Figma",
        "configuration",
        "documentation",
    })
    void grounded(String item) {
        assertThat(GroundingCheck.isGrounded(item, DESCRIPTION)).isTrue();
    }

    @ParameterizedTest(name = "\"{0}\" is not grounded")
    @CsvSource(delimiter = ';', value = {
        "Master's degree",
        "Bachelor's degree",
        "REST API design",
        "data modeling",
        "Kubernetes",
        "Docker",
        "Java",
        "JavaScript",
        "experience",
    })
    void notGrounded(String item) {
        assertThat(GroundingCheck.isGrounded(item, DESCRIPTION)).isFalse();
    }
}
