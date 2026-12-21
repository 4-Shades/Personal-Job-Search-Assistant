package jobassistant.testfixtures.labeled;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The matcher decides the recall number, so it gets its own tests. */
@Tag("unit")
@DisplayName("Label matcher")
class LabelMatcherTest {

    @ParameterizedTest(name = "\"{1}\" matches label \"{0}\"")
    @CsvSource(delimiter = ';', value = {
        "Spring Boot; Spring Boot",
        "Spring Boot; Experience with Spring Boot",
        "spring boot; SPRING BOOT",
        "REST API design|RESTful API; RESTful APIs",
        "scikit-learn|sklearn; scikit learn",
        "CI/CD; CI/CD pipelines",
        "C#; C#",
        "Node.js|Node; Node.js",
        ".NET|.NET Core; .NET 6",
        "CompTIA Security+|Security+; Security+ certification",
        "VLAN|VLANs; VLANs",
        "unit testing|unit tests; writes unit tests",
    })
    void matches(String label, String item) {
        assertThat(LabelMatcher.matches(label, item)).isTrue();
    }

    @ParameterizedTest(name = "\"{1}\" does not match label \"{0}\"")
    @CsvSource(delimiter = ';', value = {
        "Java; JavaScript",
        "C#; C++",
        "Go; Google Analytics",
        "Platform Developer I; Platform Developer II",
        "Docker; Kubernetes",
        "SQL; MySQL",
    })
    void doesNotMatch(String label, String item) {
        assertThat(LabelMatcher.matches(label, item)).isFalse();
    }

    @Test
    @DisplayName("a label matches when any item in the list matches")
    void matchesAnyItem() {
        assertThat(LabelMatcher.matchesAny("Docker", List.of("Java", "Docker and Kubernetes"))).isTrue();
        assertThat(LabelMatcher.matchesAny("Docker", List.of("Java", "Kubernetes"))).isFalse();
    }

    @Test
    @DisplayName("reports show the first spelling of a label")
    void displaysFirstSpelling() {
        assertThat(LabelMatcher.display("REST API design|RESTful API")).isEqualTo("REST API design");
    }
}
