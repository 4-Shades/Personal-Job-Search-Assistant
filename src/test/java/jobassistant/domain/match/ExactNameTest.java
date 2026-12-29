package jobassistant.domain.match;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("unit")
@Tag("SRS-31")
@DisplayName("Exact name")
class ExactNameTest {

    @ParameterizedTest(name = "\"{0}\" in \"{1}\": {2}")
    @CsvSource(delimiter = '|', textBlock = """
            Java            | Java programming in a 6-month OJT   | true
            java            | Java                                | true
            Java            | JavaScript                          | false
            JavaScript      | Java                                | false
            C               | C++ and C#                          | false
            C               | Embedded C on a microcontroller     | true
            C               | C-level reporting                   | false
            C#              | C# and .NET                         | true
            .NET            | C# and .NET                         | true
            Node            | Node.js services                    | false
            Node.js         | Built services with Node.js.        | true
            SQL             | NoSQL databases                     | false
            Go              | Willing to go the extra mile        | false
            Go              | Go services                         | true
            R               | R&D assistant                       | false
            HTML            | HTML5 and CSS3                      | true
            Spring Boot     | Spring  Boot: REST services         | true
            unit testing    | Wrote unit-testing guides           | true
            PostgreSQL      | PostgreSQL 15                       | true
            """)
    @DisplayName("must stand on its own in the evidence")
    void standsAlone(String name, String evidence, boolean expected) {
        assertThat(ExactName.in(name, evidence)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "\"{0}\" without its version: {1}")
    @CsvSource(delimiter = '|', textBlock = """
            Java 17    | Java
            Python 3.x | Python
            Go 1.22+   | Go
            HTML5      | HTML
            S3         | S3
            EC2        | EC2
            Java       | Java
            """)
    @DisplayName("a version is taken off only when the rest is still a name")
    void withoutVersion(String name, String expected) {
        assertThat(ExactName.withoutVersion(name)).isEqualTo(expected);
    }
}
