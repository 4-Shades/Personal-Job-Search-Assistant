package jobassistant.infra.llm;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import java.time.LocalDate;
import jobassistant.domain.job.WorkArrangement;
import jobassistant.testfixtures.ScriptedChatModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
@DisplayName("Requirement extractor")
class RequirementExtractorTest {

    private static final String DESCRIPTION = "Junior Java Developer. Requires Java and Spring Boot.";

    /** A complete, valid reply. Placeholders let each test change one field. */
    private static String reply(String years, String arrangement, String deadline, String requiredSkills) {
        return """
                {
                  "requiredSkills": %s,
                  "requiredTechnologies": ["Java", "Spring Boot"],
                  "preferredSkills": [],
                  "preferredTechnologies": ["Docker"],
                  "requiredQualifications": ["Bachelor's degree in Computer Science"],
                  "preferredQualifications": [],
                  "minimumYearsExperience": %s,
                  "workArrangement": %s,
                  "deadline": %s
                }
                """.formatted(requiredSkills, years, arrangement, deadline);
    }

    private static String validReply() {
        return reply("2", "\"HYBRID\"", "\"2027-01-31\"", "[\"REST API design\"]");
    }

    private static ExtractionAttempt extractWithReply(String reply) {
        return new RequirementExtractor(ScriptedChatModel.replying(reply), ExtractionPrompt.load())
                .extract(DESCRIPTION);
    }

    @Nested
    @DisplayName("valid output")
    class ValidOutput {

        @Test
        @Tag("SRS-21")
        @DisplayName("is parsed into typed requirements")
        void isParsed() {
            ExtractionAttempt attempt = extractWithReply(validReply());

            assertThat(attempt.isValid()).isTrue();
            ExtractedJobRequirements requirements = attempt.requirements().orElseThrow();
            assertThat(requirements.requiredTechnologies()).containsExactly("Java", "Spring Boot");
            assertThat(requirements.requiredSkills()).containsExactly("REST API design");
            assertThat(requirements.preferredTechnologies()).containsExactly("Docker");
            assertThat(requirements.minimumYears()).hasValue(2);
            assertThat(requirements.workArrangement()).isEqualTo(WorkArrangement.HYBRID);
            assertThat(requirements.deadlineDate()).contains(LocalDate.of(2027, 1, 31));
        }

        @Test
        @Tag("SRS-22")
        @DisplayName("records values the job does not state as not stated")
        void recordsNotStated() {
            ExtractionAttempt attempt = extractWithReply(reply("-1", "\"NOT_STATED\"", "\"NOT_STATED\"", "[]"));

            ExtractedJobRequirements requirements = attempt.requirements().orElseThrow();
            assertThat(requirements.minimumYears()).isEmpty();
            assertThat(requirements.deadlineDate()).isEmpty();
            assertThat(requirements.workArrangement()).isEqualTo(WorkArrangement.NOT_STATED);
            assertThat(requirements.requiredSkills()).isEmpty();
        }

        @Test
        @DisplayName("ignores extra fields the schema does not define")
        void ignoresExtraFields() {
            String withExtra = validReply().replaceFirst("\\{", "{ \"salary\": \"negotiable\",");

            assertThat(extractWithReply(withExtra).isValid()).isTrue();
        }
    }

    @Nested
    @DisplayName("invalid output")
    class InvalidOutput {

        @Test
        @DisplayName("prose instead of JSON is invalid")
        void proseIsInvalid() {
            ExtractionAttempt attempt = extractWithReply("Sure! The job needs Java and Spring Boot.");

            assertThat(attempt.isValid()).isFalse();
            assertThat(attempt.requirements()).isEmpty();
            assertThat(attempt.problems()).singleElement().asString().startsWith("not valid JSON");
        }

        @Test
        @DisplayName("empty output is invalid")
        void emptyIsInvalid() {
            assertThat(extractWithReply("  ").problems()).containsExactly("empty output");
        }

        @Test
        @DisplayName("a missing field is invalid")
        void missingFieldIsInvalid() {
            String withoutDeadline = validReply().replaceFirst(",\\s*\"deadline\": \"2027-01-31\"", "");

            assertThat(extractWithReply(withoutDeadline).problems()).containsExactly("deadline: must not be null");
        }

        @Test
        @DisplayName("a deadline that is not a real date is invalid")
        void impossibleDateIsInvalid() {
            ExtractionAttempt attempt = extractWithReply(reply("2", "\"HYBRID\"", "\"2027-02-30\"", "[]"));

            assertThat(attempt.isValid()).isFalse();
            assertThat(attempt.problems()).anyMatch(p -> p.startsWith("deadlineValid"));
        }

        @Test
        @DisplayName("a deadline in another format is invalid")
        void otherDateFormatIsInvalid() {
            ExtractionAttempt attempt = extractWithReply(reply("2", "\"HYBRID\"", "\"January 31, 2027\"", "[]"));

            assertThat(attempt.problems()).anyMatch(p -> p.startsWith("deadline:"));
        }

        @Test
        @DisplayName("years outside 0 to 40, other than -1, are invalid")
        void yearsOutOfRangeAreInvalid() {
            assertThat(extractWithReply(reply("99", "\"HYBRID\"", "\"NOT_STATED\"", "[]")).isValid()).isFalse();
            assertThat(extractWithReply(reply("-5", "\"HYBRID\"", "\"NOT_STATED\"", "[]")).isValid()).isFalse();
        }

        @Test
        @DisplayName("an unknown work arrangement is invalid")
        void unknownArrangementIsInvalid() {
            assertThat(extractWithReply(reply("2", "\"SOMETIMES\"", "\"NOT_STATED\"", "[]")).isValid()).isFalse();
        }

        @Test
        @DisplayName("a blank list item is invalid")
        void blankItemIsInvalid() {
            ExtractionAttempt attempt = extractWithReply(reply("2", "\"HYBRID\"", "\"NOT_STATED\"", "[\" \"]"));

            assertThat(attempt.problems()).anyMatch(p -> p.startsWith("requiredSkills"));
        }
    }

    @Nested
    @DisplayName("request")
    class Request {

        @Test
        @Tag("SRS-25")
        @DisplayName("puts the description only in the user message, inside the data tags")
        void descriptionOnlyInUserMessage() {
            var model = ScriptedChatModel.replying(validReply());

            new RequirementExtractor(model, ExtractionPrompt.load()).extract(DESCRIPTION);

            ChatRequest request = model.lastRequest();
            assertThat(request.messages()).hasSize(2);
            ChatMessage system = request.messages().get(0);
            ChatMessage user = request.messages().get(1);
            assertThat(system).isInstanceOf(SystemMessage.class);
            assertThat(((SystemMessage) system).text()).doesNotContain(DESCRIPTION);
            assertThat(((UserMessage) user).singleText())
                    .startsWith(ExtractionPrompt.OPEN_TAG)
                    .contains(DESCRIPTION)
                    .endsWith(ExtractionPrompt.CLOSE_TAG);
        }

        @Test
        @Tag("SRS-25")
        @DisplayName("offers the model no tools")
        void offersNoTools() {
            var model = ScriptedChatModel.replying(validReply());

            new RequirementExtractor(model, ExtractionPrompt.load()).extract(DESCRIPTION);

            assertThat(model.lastRequest().toolSpecifications()).isNullOrEmpty();
        }

        @Test
        @Tag("SRS-21")
        @DisplayName("asks for JSON that follows the requirements schema")
        void asksForSchemaJson() {
            var model = ScriptedChatModel.replying(validReply());

            new RequirementExtractor(model, ExtractionPrompt.load()).extract(DESCRIPTION);

            var format = model.lastRequest().responseFormat();
            assertThat(format.type()).isEqualTo(ResponseFormatType.JSON);
            assertThat(format.jsonSchema().name()).isEqualTo("JobRequirements");
        }
    }
}
