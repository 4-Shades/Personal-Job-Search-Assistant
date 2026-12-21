package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** R3 from the phase 2 spike: deadline and years read from the text without the model. */
@Tag("unit")
@Tag("SRS-21")
@Tag("SRS-22")
@DisplayName("Text fields")
class TextFieldsTest {

    @Nested
    @DisplayName("deadline")
    class Deadline {

        @ParameterizedTest(name = "\"{0}\" gives {1}")
        @CsvSource(delimiter = ';', value = {
            "Apply by January 31, 2027.; 2027-01-31",
            "Deadline for applications: 15 February 2027.; 2027-02-15",
            "Applications close on 2027-01-20.; 2027-01-20",
            "Send your resume on or before December 30, 2026.; 2026-12-30",
            "Applications are accepted until February 5, 2027.; 2027-02-05",
            "Deadline: March 1, 2027; 2027-03-01",
            "Apply before 2027-02-28.; 2027-02-28",
            "Apply by Jan. 3rd, 2027; 2027-01-03",
        })
        void findsDeadline(String text, LocalDate expected) {
            assertThat(TextFields.deadline("Some job.\n" + text + "\nThanks.")).contains(expected);
        }

        @Test
        @DisplayName("a date on a line without a deadline word is not a deadline")
        void ignoresOtherDates() {
            assertThat(TextFields.deadline("Founded on January 5, 2010.\nWe build apps.")).isEmpty();
        }

        @Test
        @DisplayName("no date means not stated")
        void noDate() {
            assertThat(TextFields.deadline("Apply now! Positions are limited.")).isEmpty();
        }

        @Test
        @DisplayName("an impossible date is ignored")
        void impossibleDate() {
            assertThat(TextFields.deadline("Apply by February 30, 2027.")).isEmpty();
        }
    }

    @Nested
    @DisplayName("minimum years")
    class Years {

        @ParameterizedTest(name = "\"{0}\" gives {1}")
        @CsvSource(delimiter = ';', value = {
            "At least 1 year of experience developing applications; 1",
            "2+ years of experience in software testing; 2",
            "3 or more years in a DevOps role; 3",
            "3-5 years of experience in C#; 3",
            "Minimum 3 years as a Business Analyst; 3",
            "You'll need at least 2 years of experience writing Go; 2",
            "two years of experience in sales; 2",
            "Requires 5 years in Java and 2 years in Kotlin; 2",
        })
        void findsYears(String text, int expected) {
            assertThat(TextFields.minimumYears(text)).hasValue(expected);
        }

        @ParameterizedTest(name = "\"{0}\" states no years")
        @CsvSource(delimiter = ';', value = {
            "Proven experience building Android apps",
            "Machine Learning Intern (6 months)",
            "We offer 13th month pay",
            "Our company was founded 10 years ago",
            "24/7 shifting schedule",
        })
        void noYears(String text) {
            assertThat(TextFields.minimumYears(text)).isEmpty();
        }
    }
}
