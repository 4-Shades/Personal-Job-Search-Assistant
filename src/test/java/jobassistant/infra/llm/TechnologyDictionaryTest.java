package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** R4 from the phase 2 spike: known technologies are recognized without the model. */
@Tag("unit")
@Tag("SRS-21")
@DisplayName("Technology dictionary")
class TechnologyDictionaryTest {

    private final TechnologyDictionary dictionary = TechnologyDictionary.load();

    @ParameterizedTest(name = "\"{0}\" is a technology")
    @CsvSource(delimiter = ';', value = {
        "Java", "java", "Spring Boot", "PostgreSQL", "Node.js", "C#", "C++", ".NET",
        "HTML5", "CSS3", "Windows 10/11", "Java 17", "OAuth 2.0", "Microsoft 365", "scikit-learn",
    })
    void known(String item) {
        assertThat(dictionary.isTechnology(item)).isTrue();
    }

    @ParameterizedTest(name = "\"{0}\" is not a technology")
    @CsvSource(delimiter = ';', value = {
        "REST API design", "communication", "unit testing", "Agile", "Windows troubleshooting",
        "data modeling", "customer service",
    })
    void notKnown(String item) {
        assertThat(dictionary.isTechnology(item)).isFalse();
    }
}
